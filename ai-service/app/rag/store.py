"""
向量存储：PostgreSQL + pgvector（生产模式）
- 512维 BGE 向量，vector(512) 类型
- 余弦距离运算符 <=>
- 数据持久化在 PG，服务重启不丢失
- 保留 SQLite 兜底，无 PG 时可降级
"""
import os
import time
import numpy as np
from typing import List, Dict, Any, Optional

# ---------- 读取 .env ----------
_ENV_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".env")
def _load_env():
    env = {}
    # store.py 在 ai-service/app/rag/ 下，.env 在 ai-service/ 下
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".env")
    if os.path.exists(p):
        with open(p, encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line and not line.startswith("#") and "=" in line:
                    k, v = line.split("=", 1)
                    env[k.strip()] = v.strip()
    return env

_env = _load_env()

STORAGE_MODE = os.getenv("RAG_STORAGE_MODE", _env.get("RAG_STORAGE_MODE", "pg")).lower()

# ---------- PG 连接 ----------
import psycopg2
import psycopg2.extras

_pg_conn = None

def _pg_dsn() -> str:
    return (
        f"host={_env.get('RAG_PG_HOST','localhost')} "
        f"port={_env.get('RAG_PG_PORT','5432')} "
        f"dbname={_env.get('RAG_PG_DB','hospital_rag')} "
        f"user={_env.get('RAG_PG_USER','rag_owner')} "
        f"password={_env.get('RAG_PG_PASSWORD','')}"
    )

def _get_pg():
    global _pg_conn
    if _pg_conn is not None:
        try:
            _pg_conn.execute("SELECT 1")
            return _pg_conn
        except Exception:
            _pg_conn = None
    try:
        conn = psycopg2.connect(_pg_dsn())
        conn.autocommit = True
        _pg_conn = conn
        return conn
    except Exception as e:
        print(f"[RAG] PG 连接失败: {e}")
        return None

def init_pg_schema():
    """初始化 pgvector 表结构（幂等）"""
    conn = _get_pg()
    if not conn:
        return False
    cur = conn.cursor()
    # 确保 vector 扩展存在
    cur.execute("CREATE EXTENSION IF NOT EXISTS vector;")
    # 文档表
    cur.execute("""
        CREATE TABLE IF NOT EXISTS documents (
            id TEXT PRIMARY KEY,
            filename TEXT, title TEXT, source TEXT,
            uploaded_at TEXT, chunk_count INTEGER
        )
    """)
    # chunks 表：512维向量
    cur.execute("""
        CREATE TABLE IF NOT EXISTS chunks (
            id TEXT PRIMARY KEY,
            doc_id TEXT,
            text TEXT,
            page INTEGER,
            heading TEXT,
            chunk_index INTEGER,
            embedding vector(512),
            created_at TEXT
        )
    """)
    # HNSW 索引（余弦距离）
    cur.execute("""
        CREATE INDEX IF NOT EXISTS chunks_embedding_idx
        ON chunks USING hnsw (embedding vector_cosine_ops)
    """)
    cur.execute("""
        CREATE INDEX IF NOT EXISTS chunks_doc_id_idx ON chunks(doc_id)
    """)
    print("[RAG] pgvector 表结构初始化完成")
    return True

def get_storage_mode() -> str:
    if STORAGE_MODE == "pg" and _get_pg() is not None:
        return "pg"
    return "sqlite_memory"

# ---------- 文档 CRUD（pg 实现） ----------

def upsert_document(doc: Dict[str, Any], chunks: List[Dict[str, Any]]):
    mode = get_storage_mode()
    now = time.strftime("%Y-%m-%d %H:%M:%S")
    conn = _get_pg()

    if mode == "pg" and conn:
        cur = conn.cursor()
        # 重复检测：先删旧
        cur.execute("DELETE FROM chunks WHERE doc_id=%s", (doc["id"],))
        cur.execute("DELETE FROM documents WHERE id=%s", (doc["id"],))
        cur.execute(
            "INSERT INTO documents (id, filename, title, source, uploaded_at, chunk_count) VALUES (%s,%s,%s,%s,%s,%s)",
            (doc["id"], doc["filename"], doc.get("title", ""), doc.get("source", ""), now, len(chunks)),
        )
        # 批量插入 chunks（向量用 psycopg2 适配器）
        for c in chunks:
            emb = np.array(c["embedding"], dtype=np.float32).tolist()
            emb_str = "[" + ",".join(str(x) for x in emb) + "]"
            cur.execute(
                "INSERT INTO chunks (id, doc_id, text, page, heading, chunk_index, embedding, created_at) VALUES (%s,%s,%s,%s,%s,%s,%s::vector,%s)",
                (c["id"], doc["id"], c["text"], c.get("page"), c.get("heading", ""),
                 c.get("chunk_index", 0), emb_str, now),
            )
        return mode

    # sqlite 兜底
    import sqlite3
    _SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")
    os.makedirs(os.path.dirname(_SQLITE_PATH), exist_ok=True)
    c2 = sqlite3.connect(_SQLITE_PATH)
    c2.execute("""CREATE TABLE IF NOT EXISTS documents (id TEXT PRIMARY KEY, filename TEXT, title TEXT, source TEXT, uploaded_at TEXT, chunk_count INTEGER)""")
    c2.execute("""CREATE TABLE IF NOT EXISTS chunks (id TEXT PRIMARY KEY, doc_id TEXT, text TEXT, page INTEGER, heading TEXT, chunk_index INTEGER, embedding BLOB, created_at TEXT)""")
    c2.execute("DELETE FROM chunks WHERE doc_id=?", (doc["id"],))
    c2.execute("DELETE FROM documents WHERE id=?", (doc["id"],))
    c2.execute("INSERT INTO documents VALUES (?,?,?,?,?,?)",
               (doc["id"], doc["filename"], doc.get("title",""), doc.get("source",""), now, len(chunks)))
    for c in chunks:
        eb = np.array(c["embedding"], dtype=np.float32).tobytes()
        c2.execute("INSERT INTO chunks VALUES (?,?,?,?,?,?,?,?)",
                   (c["id"], doc["id"], c["text"], c.get("page"), c.get("heading",""), c.get("chunk_index",0), eb, now))
    c2.commit(); c2.close()
    return "sqlite_memory"


def delete_document(doc_id: str) -> bool:
    conn = _get_pg()
    if get_storage_mode() == "pg" and conn:
        cur = conn.cursor()
        cur.execute("DELETE FROM chunks WHERE doc_id=%s", (doc_id,))
        cur.execute("DELETE FROM documents WHERE id=%s", (doc_id,))
        return True
    import sqlite3
    _SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")
    c2 = sqlite3.connect(_SQLITE_PATH)
    cur = c2.execute("DELETE FROM chunks WHERE doc_id=?", (doc_id,))
    c2.execute("DELETE FROM documents WHERE id=?", (doc_id,))
    c2.commit(); c2.close()
    return cur.rowcount > 0


def list_documents() -> List[Dict[str, Any]]:
    conn = _get_pg()
    result = []
    if get_storage_mode() == "pg" and conn:
        cur = conn.cursor(cursor_factory=psycopg2.extras.RealDictCursor)
        cur.execute("SELECT * FROM documents ORDER BY uploaded_at DESC")
        for r in cur.fetchall():
            result.append(dict(r))
        return result
    import sqlite3
    _SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")
    c2 = sqlite3.connect(_SQLITE_PATH)
    c2.row_factory = sqlite3.Row
    for r in c2.execute("SELECT * FROM documents ORDER BY uploaded_at DESC").fetchall():
        result.append(dict(r))
    c2.close()
    return result


def get_all_chunks() -> List[Dict[str, Any]]:
    """读取所有 chunk（用于 BM25 关键词检索）"""
    conn = _get_pg()
    chunks = []
    if get_storage_mode() == "pg" and conn:
        cur = conn.cursor(cursor_factory=psycopg2.extras.RealDictCursor)
        cur.execute("""
            SELECT c.id, c.doc_id, c.text, c.page, c.heading, c.chunk_index, c.embedding,
                   d.filename, d.title, d.source
            FROM chunks c JOIN documents d ON c.doc_id = d.id
        """)
        for r in cur.fetchall():
            d = dict(r)
            # embedding 转 numpy
            emb_str = d["embedding"]
            if isinstance(emb_str, str):
                emb_str = emb_str.strip("[]")
                d["embedding"] = np.array([float(x) for x in emb_str.split(",")], dtype=np.float32)
            chunks.append(d)
        return chunks
    import sqlite3
    _SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")
    c2 = sqlite3.connect(_SQLITE_PATH)
    c2.row_factory = sqlite3.Row
    for r in c2.execute("""
        SELECT c.id, c.doc_id, c.text, c.page, c.heading, c.chunk_index, c.embedding,
               d.filename, d.title, d.source
        FROM chunks c JOIN documents d ON c.doc_id = d.id
    """).fetchall():
        d = dict(r)
        d["embedding"] = np.frombuffer(d["embedding"], dtype=np.float32)
        chunks.append(d)
    c2.close()
    return chunks


def vector_search(query_vec: np.ndarray, top_k: int = 10) -> List[Dict[str, Any]]:
    """pgvector 余弦距离检索（<=>），返回带距离的结果"""
    conn = _get_pg()
    if get_storage_mode() != "pg" or not conn:
        return []
    cur = conn.cursor(cursor_factory=psycopg2.extras.RealDictCursor)
    q_str = "[" + ",".join(str(float(x)) for x in query_vec.tolist()) + "]"
    cur.execute("""
        SELECT c.id, c.doc_id, c.text, c.page, c.heading, c.chunk_index,
               d.filename, d.title, d.source,
               (c.embedding <=> %s::vector) AS distance
        FROM chunks c JOIN documents d ON c.doc_id = d.id
        ORDER BY c.embedding <=> %s::vector
        LIMIT %s
    """, (q_str, q_str, top_k))
    results = []
    for r in cur.fetchall():
        results.append(dict(r))
    return results


def find_duplicate(filename: str) -> Optional[Dict[str, Any]]:
    conn = _get_pg()
    if get_storage_mode() == "pg" and conn:
        cur = conn.cursor(cursor_factory=psycopg2.extras.RealDictCursor)
        cur.execute("SELECT * FROM documents WHERE filename=%s", (filename,))
        r = cur.fetchone()
        return dict(r) if r else None
    import sqlite3
    _SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")
    c2 = sqlite3.connect(_SQLITE_PATH)
    c2.row_factory = sqlite3.Row
    r = c2.execute("SELECT * FROM documents WHERE filename=?", (filename,)).fetchone()
    c2.close()
    return dict(r) if r else None
