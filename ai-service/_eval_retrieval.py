"""
RAG 检索效果评估（不调用 LLM，纯检索指标）。
对比: BM25 / BGE语义 / 混合(BM25+BGE+RRF)
指标: Recall@1/3/5, MRR, 平均检索延迟
预期文档匹配: chunk 所属文档标题包含 expect_doc（去 .md）
"""
import os, sys, json, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app.rag.retriever import retrieve_bm25, retrieve_semantic, retrieve_hybrid

EVAL_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "questions.json")

def load_eval():
    with open(EVAL_PATH, encoding="utf-8") as f:
        data = json.load(f)
    return data["eval_set"]

def hit(chunks, expect_doc):
    """返回首个命中 expect_doc 的 rank(0-based)，未命中返回 -1"""
    if expect_doc is None:
        return None  # 无答案类不计入召回
    for i, c in enumerate(chunks):
        title = (c.get("title") or c.get("filename") or "").replace(".md", "")
        if expect_doc in title or title in expect_doc:
            return i
    return -1

def evaluate(retrieve_fn, name, questions):
    recall = {1: 0, 3: 0, 5: 0}
    mrr = 0.0
    latencies = []
    answered = 0
    no_answer_correct = 0
    no_answer_total = 0

    for item in questions:
        q = item["q"]
        expect = item["expect_doc"]

        t0 = time.time()
        chunks = retrieve_fn(q, top_k=5)
        lat = (time.time() - t0) * 1000
        latencies.append(lat)

        if expect is None:
            # 无答案类: 正确 = 检索无结果或结果为空
            no_answer_total += 1
            if not chunks:
                no_answer_correct += 1
            continue

        answered += 1
        rank = hit(chunks, expect)
        if rank >= 0:
            for k in (1, 3, 5):
                if rank < k:
                    recall[k] += 1
            mrr += 1.0 / (rank + 1)

    print(f"\n===== {name} =====")
    if answered:
        for k in (1, 3, 5):
            print(f"  Recall@{k}: {recall[k]/answered:.3f} ({recall[k]}/{answered})")
        print(f"  MRR: {mrr/answered:.3f}")
    print(f"  平均检索延迟: {sum(latencies)/len(latencies):.1f} ms")
    if no_answer_total:
        print(f"  无答案拒答正确率: {no_answer_correct}/{no_answer_total}")

    return {
        "recall@1": recall[1]/answered if answered else 0,
        "recall@3": recall[3]/answered if answered else 0,
        "recall@5": recall[5]/answered if answered else 0,
        "mrr": mrr/answered if answered else 0,
        "avg_latency_ms": sum(latencies)/len(latencies),
        "no_answer_correct": no_answer_correct,
        "no_answer_total": no_answer_total,
        "answered": answered,
    }

def main():
    questions = load_eval()
    # 预热（加载 BGE 模型）
    print("预热模型...")
    retrieve_semantic("测试", top_k=1)
    print(f"评估问题数: {len(questions)}（含 {sum(1 for q in questions if not q['expect_doc'])} 条无答案）")

    results = {}
    results["bm25"] = evaluate(retrieve_bm25, "BM25 关键词检索", questions)
    results["semantic"] = evaluate(retrieve_semantic, "BGE 语义检索", questions)
    results["hybrid"] = evaluate(retrieve_hybrid, "BM25+BGE+RRF 混合检索", questions)

    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "retrieval_results.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(results, f, ensure_ascii=False, indent=2)
    print(f"\n结果已保存: {out}")

if __name__ == "__main__":
    main()
