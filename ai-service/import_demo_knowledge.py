"""批量导入演示知识库文档"""
import os, sys, uuid
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app.rag.parser import parse_document
from app.rag.chunker import chunk_document
from app.rag.embedder import embed_texts
from app.rag.store import upsert_document, list_documents, find_duplicate

KNOWLEDGE_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "knowledge")

# 导入 knowledge 目录下全部 .md 文档（已存在的跳过）
all_files = sorted([f for f in os.listdir(KNOWLEDGE_DIR) if f.endswith(".md")])
print(f"待导入文档: {len(all_files)} 份")

for fname in all_files:
    # 重复检测
    if find_duplicate(fname):
        print(f"跳过(已存在): {fname}")
        continue
    fpath = os.path.join(KNOWLEDGE_DIR, fname)
    title = os.path.splitext(fname)[0]
    doc_id = "doc-" + uuid.uuid4().hex[:12]

    parsed = parse_document(fpath)
    chunks = chunk_document(parsed)
    texts = [c["text"] for c in chunks]
    embs = embed_texts(texts)

    records = [{"id": "%s-c%d" % (doc_id, i), "text": c["text"], "page": c.get("page"),
                "heading": c.get("heading", ""), "chunk_index": i, "embedding": e}
               for i, (c, e) in enumerate(zip(chunks, embs))]
    upsert_document({"id": doc_id, "filename": fname, "title": title, "source": "演示知识库"}, records)
    print("导入 %s: %d 块" % (title, len(chunks)))

print()
print("当前文档总数:", len(list_documents()))
