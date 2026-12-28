"""
向量存储：PostgreSQL + pgvector
本地无 PG 时自动降级为 SQLite + numpy 内存向量检索（仅用于开发演示）。
"""
import os
import json
import time
from typing import List, Dict, Any, Optional
import numpy as np

# 存储模式：pg | sqlite_memory
STORAGE_MODE = os.getenv("RAG_STORAGE_MODE", "sqlite_memory").lower()

# ---------- SQLite 内存存储（开发模式） ----------
try:
    import sqlite3
except ImportError:
    sqlite3 = None

_SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "data", "rag_store.db")


def _ensure_sqlite_dir():
    d = os.path.dirname(_SQLITE_PATH)
    os.makedirs(d, exist_ok=True)


def _sqlite_conn():
    _ensure_sqlite_dir()
    conn = sqlite3.connect(_SQLITE_PATH)
    conn.execute("""CREATE TABLE IF NOT EXISTS documents (
        id TEXT PRIMARY KEY, filename TEXT, title TEXT, source TEXT,
        uploaded_at TEXT, chunk_count INTEGER)""")
    conn.execute("""CREATE TABLE IF NOT EXISTS chunks (
        id TEXT PRIMARY KEY, doc_id TEXT, text TEXT, page INTEGER,
        heading TEXT, chunk_index INTEGER, embedding BLOB, created_at TEXT)""")
    conn.commit()
    return conn


# ---------- pgvector 存储（生产模式） ----------
_pg_engine = None

def _get_pg_engine():
    global _pg_engine
    if _pg_engine is not None:
        return _pg_engine
    try:
        from sqlalchemy import create_engine
        url = os.getenv("RAG_PG_URL", "postgresql://hospital:hospital123@localhost:5432/hospital")
        _pg_engine = create_engine(url)
        return _pg_engine
    except Exception as e:
        print(f"[RAG] PG 连接失败，降级到 sqlite: {e}")
        return None


def get_storage_mode() -> str:
    """返回当前实际使用的存储模式"""
    if STORAGE_MODE == "pg" and _get_pg_engine() is not None:
        return "pg"
    return "sqlite_memory"


# ---------- 文档 CRUD ----------

def upsert_document(doc: Dict[str, Any], chunks: List[Dict[str, Any]]):
    """
    写入文档及其 chunks。
    doc: {"id", "filename", "title", "source"}
    chunks: [{"id", "text", "page", "heading", "chunk_index", "embedding": np.ndarray}]
    """
    mode = get_storage_mode()
    now = time.strftime("%Y-%m-%d %H:%M:%S")

    if mode == "sqlite_memory":
        conn = _sqlite_conn()
        # 重复检测：先删旧 chunks
        conn.execute("DELETE FROM chunks WHERE doc_id=?", (doc["id"],))
        conn.execute("DELETE FROM documents WHERE id=?", (doc["id"],))
        conn.execute(
            "INSERT INTO documents (id, filename, title, source, uploaded_at, chunk_count) VALUES (?,?,?,?,?,?)",
            (doc["id"], doc["filename"], doc.get("title", ""), doc.get("source", ""), now, len(chunks)),
        )
        for c in chunks:
            emb_bytes = np.array(c["embedding"], dtype=np.float32).tobytes()
            conn.execute(
                "INSERT INTO chunks (id, doc_id, text, page, heading, chunk_index, embedding, created_at) VALUES (?,?,?,?,?,?,?,?)",
                (c["id"], doc["id"], c["text"], c.get("page"), c.get("heading", ""),
                 c.get("chunk_index", 0), emb_bytes, now),
            )
        conn.commit()
        conn.close()
    return mode


def delete_document(doc_id: str) -> bool:
    mode = get_storage_mode()
    if mode == "sqlite_memory":
        conn = _sqlite_conn()
        cur = conn.execute("DELETE FROM chunks WHERE doc_id=?", (doc_id,))
        conn.execute("DELETE FROM documents WHERE id=?", (doc_id,))
        conn.commit()
        conn.close()
        return cur.rowcount > 0
    return False


def list_documents() -> List[Dict[str, Any]]:
    mode = get_storage_mode()
    result = []
    if mode == "sqlite_memory":
        conn = _sqlite_conn()
        conn.row_factory = sqlite3.Row
        rows = conn.execute("SELECT * FROM documents ORDER BY uploaded_at DESC").fetchall()
        for r in rows:
            result.append(dict(r))
        conn.close()
    return result


def get_all_chunks() -> List[Dict[str, Any]]:
    """读取所有 chunk 及其向量（用于检索）"""
    mode = get_storage_mode()
    chunks = []
    if mode == "sqlite_memory":
        conn = _sqlite_conn()
        conn.row_factory = sqlite3.Row
        rows = conn.execute("""
            SELECT c.id, c.doc_id, c.text, c.page, c.heading, c.chunk_index, c.embedding,
                   d.filename, d.title, d.source
            FROM chunks c JOIN documents d ON c.doc_id = d.id
        """).fetchall()
        for r in rows:
            d = dict(r)
            d["embedding"] = np.frombuffer(d["embedding"], dtype=np.float32)
            chunks.append(d)
        conn.close()
    return chunks


def find_duplicate(filename: str) -> Optional[Dict[str, Any]]:
    """按文件名检测重复文档"""
    if get_storage_mode() == "sqlite_memory":
        conn = _sqlite_conn()
        conn.row_factory = sqlite3.Row
        row = conn.execute("SELECT * FROM documents WHERE filename=?", (filename,)).fetchone()
        conn.close()
        return dict(row) if row else None
    return None
