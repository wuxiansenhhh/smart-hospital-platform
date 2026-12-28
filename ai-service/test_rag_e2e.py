"""RAG 端到端测试脚本"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app.rag.retriever import retrieve_hybrid, retrieve_bm25, retrieve_semantic
from app.rag.generator import generate_answer

# 测试混合检索
q = "急诊胸痛患者应该等多久"
print("=== 混合检索 (query: %s) ===" % q)
for r in retrieve_hybrid(q, top_k=3):
    print("  score=%.4f | %s | %s..." % (r["final_score"], r.get("title"), r["text"][:40]))

print()
print("=== RAG 问答 ===")
result = generate_answer("线上挂号提前几天开放", top_k=3)
print("has_evidence:", result["has_evidence"])
print("llm_used:", result["llm_used"])
print("answer 前 200 字:", result["answer"][:200])
print("来源数:", len(result["sources"]))
for s in result["sources"]:
    print("  %s %s (score %.4f)" % (s["ref"], s["title"], s["score"]))

print()
print("RETRIEVE_OK")
