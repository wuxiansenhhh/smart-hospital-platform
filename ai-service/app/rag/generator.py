"""
RAG 答案生成：统一 LLM 客户端 + 证据充分性门控 + 无依据拒答 + 来源引用
双层门控:
  1. 检索层相关性阈值 (SEMANTIC_RELEVANCE_THRESHOLD)
  2. 生成层证据充分性判断 (LLM 判断是否足以回答)
阈值只在 dev_set 上调参, eval_set 不用于调参。
"""
import os
import re
from typing import List, Dict, Any

from .retriever import retrieve_hybrid, retrieve_bm25, retrieve_semantic
from app.llm import client as llm_client

# 相关性阈值(余弦相似度, 向量已归一化, 范围[-1,1])。低于此值视为无关文档。
# 该阈值在 dev_set 上调参确定。
SEMANTIC_RELEVANCE_THRESHOLD = 0.60


def _call_llm(prompt: str) -> str:
    """调用统一 LLM 客户端，失败返回空字符串"""
    resp = llm_client.chat(
        system_prompt="你是医院知识库助手。必须基于给定参考资料回答，不得编造。若资料不足，明确说'根据现有知识库无法回答'。",
        user_prompt=prompt,
        temperature=0.3,
        max_tokens=800,
    )
    return resp["content"] if resp["ok"] else ""


def _filter_relevant(chunks: List[Dict[str, Any]], mode: str) -> List[Dict[str, Any]]:
    """
    检索层门控: 按相关性阈值过滤无关文档。
    - semantic/hybrid: 用 vector_score(余弦相似度)过滤
    - bm25: 无相似度分数, 保留(由生成层门控兜底)
    """
    if mode == "bm25":
        return chunks
    relevant = []
    for c in chunks:
        sim = float(c.get("vector_score") or 0.0)
        # hybrid 模式 vector_score 可能为 0 (走RRF), 用 final_score 兜底
        if sim == 0.0:
            sim = float(c.get("final_score") or 0.0)
        if sim >= SEMANTIC_RELEVANCE_THRESHOLD:
            relevant.append(c)
    return relevant


def _build_context(chunks: List[Dict[str, Any]]) -> str:
    """把检索到的 chunks 拼成参考上下文，带编号引用"""
    parts = []
    for i, c in enumerate(chunks, 1):
        src = c.get("title") or c.get("filename") or "未知来源"
        page = c.get("page")
        ref = f"{src}" + (f" 第{page}页" if page else "")
        parts.append(f"[资料{i}] 来源:{ref}\n{c['text']}")
    return "\n\n---\n\n".join(parts)


def generate_answer(query: str, top_k: int = 4, mode: str = "hybrid") -> Dict[str, Any]:
    """
    RAG 端到端问答。
    mode: hybrid | bm25 | semantic（用于评估对比）
    """
    # 1. 检索
    if mode == "bm25":
        chunks = retrieve_bm25(query, top_k=top_k)
    elif mode == "semantic":
        chunks = retrieve_semantic(query, top_k=top_k)
    else:
        chunks = retrieve_hybrid(query, top_k=top_k)

    # 2. 检索层门控: 过滤无关文档
    chunks = _filter_relevant(chunks, mode)

    if not chunks:
        return {
            "query": query,
            "answer": "知识库中没有检索到相关内容，无法回答该问题。",
            "has_evidence": False,
            "mode": mode,
            "sources": [],
            "refused": True,
        }

    # 3. 构造上下文
    context = _build_context(chunks)

    # 4. 生成答案
    prompt = f"""请根据以下参考资料回答用户问题。要求：
1. 只使用参考资料中的信息，不要编造
2. 回答末尾用 [资料编号] 标注引用来源
3. 如果参考资料不足以回答，直接说明"根据现有知识库无法回答"

参考资料：
{context}

用户问题：{query}"""

    answer = _call_llm(prompt)

    # 5. 无 LLM Key 时的降级：返回检索摘要
    llm_used = bool(answer)
    if not answer:
        answer = "（本地模式，未调用大模型）以下是知识库中检索到的相关内容：\n\n"
        for i, c in enumerate(chunks, 1):
            src = c.get("title") or c.get("filename") or "未知来源"
            answer += f"[资料{i}] {src}：{c['text'][:200]}...\n"

    # 6. 生成层门控: 判断 LLM 是否明确拒答
    refused = bool(answer) and ("无法回答" in answer or "不足以" in answer or "没有检索到" in answer)

    # 7. 来源引用列表
    sources = []
    for i, c in enumerate(chunks, 1):
        sources.append({
            "ref": f"[资料{i}]",
            "title": c.get("title") or c.get("filename"),
            "page": c.get("page"),
            "heading": c.get("heading", ""),
            "score": round(float(c.get("final_score") or c.get("bm25_score") or c.get("vector_score")), 4),
            "text": c["text"][:150],
        })

    return {
        "query": query,
        "answer": answer,
        "has_evidence": not refused,
        "llm_used": llm_used,
        "mode": mode,
        "sources": sources,
        "refused": refused,
    }
