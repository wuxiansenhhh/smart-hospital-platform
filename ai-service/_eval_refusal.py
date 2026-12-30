"""
生成层拒答评估: 用 generate_answer 测无答案问题的拒答正确率。
与检索层评估(Recall@K/MRR)分开统计, 口径清晰。
"""
import os, sys, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app.rag.generator import generate_answer

with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "questions.json"), encoding="utf-8") as f:
    data = json.load(f)

eval_set = data["eval_set"]
no_answer = [q for q in eval_set if not q["expect_doc"]]
has_answer = [q for q in eval_set if q["expect_doc"]]

print(f"=== 生成层拒答评估 (semantic 模式, 阈值0.60) ===")
print(f"无答案问题: {len(no_answer)} 条, 有答案问题抽样: 5 条")
print()

# 1. 无答案问题: 期望被拒答 (refused=True 或 has_evidence=False)
correct_refusal = 0
print("--- 无答案问题 (期望拒答) ---")
for item in no_answer:
    r = generate_answer(item["q"], top_k=3, mode="semantic")
    refused = r.get("refused") or not r.get("has_evidence") or not r.get("sources")
    status = "拒答OK" if refused else "误答!"
    if refused:
        correct_refusal += 1
    print(f"  [{status}] {item['q'][:25]:28s} refused={r.get('refused')} sources={len(r.get('sources',[]))}")

print(f"\n无答案拒答正确率: {correct_refusal}/{len(no_answer)}")

# 2. 有答案问题抽样: 期望不被误拒
print("\n--- 有答案问题抽样 (期望不拒答) ---")
import random
random.seed(7)
sample = random.sample(has_answer, min(5, len(has_answer)))
false_refusal = 0
for item in sample:
    r = generate_answer(item["q"], top_k=3, mode="semantic")
    refused = r.get("refused") or not r.get("sources")
    status = "误拒!" if refused else "正常答"
    if refused:
        false_refusal += 1
    print(f"  [{status}] {item['q'][:25]:28s} refused={r.get('refused')}")

print(f"\n有答案误拒率: {false_refusal}/{len(sample)}")
print(f"\n=== 完成 ===")
