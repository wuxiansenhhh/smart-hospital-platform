"""
迁移 SQLite rag_store.db -> PostgreSQL pgvector
保留原 SQLite 备份，不删除。
"""
import os
import sys
import sqlite3
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from app.rag import store

SQLITE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "rag_store.db")
BACKUP_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "rag_store.db.bak")

def migrate():
    # 1. 备份 SQLite
    if os.path.exists(SQLITE_PATH) and not os.path.exists(BACKUP_PATH):
        import shutil
        shutil.copy(SQLITE_PATH, BACKUP_PATH)
        print(f"已备份 SQLite -> {BACKUP_PATH}")

    # 2. 确保 PG 表结构
    store.init_pg_schema()
    conn = store._get_pg()
    cur = conn.cursor()

    # 3. 读 SQLite
    sconn = sqlite3.connect(SQLITE_PATH)
    sconn.row_factory = sqlite3.Row
    docs = sconn.execute("SELECT * FROM documents").fetchall()
    migrated_docs = 0
    migrated_chunks = 0
    seen_filenames = set()

    for d in docs:
        d = dict(d)
        # 去重：同一 filename 只迁一次
        if d["filename"] in seen_filenames:
            print(f"  跳过重复: {d['filename']}")
            continue
        seen_filenames.add(d["filename"])

        chunks = sconn.execute("SELECT * FROM chunks WHERE doc_id=?", (d["id"],)).fetchall()
        chunk_list = []
        for c in chunks:
            c = dict(c)
            emb = np.frombuffer(c["embedding"], dtype=np.float32)
            chunk_list.append({
                "id": c["id"], "text": c["text"], "page": c["page"],
                "heading": c["heading"], "chunk_index": c["chunk_index"],
                "embedding": emb,
            })
        store.upsert_document(d, chunk_list)
        migrated_docs += 1
        migrated_chunks += len(chunk_list)
        print(f"  迁移: {d['filename']} ({len(chunk_list)} chunks)")

    sconn.close()
    print(f"\n=== 迁移完成: {migrated_docs} 文档, {migrated_chunks} chunks ===")

    # 4. 验证 PG 中的数据
    cur.execute("SELECT COUNT(*) FROM documents")
    pg_docs = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM chunks")
    pg_chunks = cur.fetchone()[0]
    print(f"PG 验证: {pg_docs} 文档, {pg_chunks} chunks")

    # 5. 验证向量维度
    cur.execute("SELECT id, vector_dims(embedding) FROM chunks LIMIT 3")
    for r in cur.fetchall():
        print(f"  chunk {r[0][:20]}... 维度={r[1]}")

if __name__ == "__main__":
    migrate()
