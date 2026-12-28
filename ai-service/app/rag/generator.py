"""
RAG 答案生成：DeepSeek LLM + 无依据拒答 + 来源引用
"""
import os
import re
from typing import List, Dict, Any

from .retriever import retrieve_hybrid, retrieve_bm25, retrieve_semantic


def _call_deepseek(prompt: str) -> str:
    """调用 DeepSeek，失败返回空字符串"""
    api_key = os.getenv("DEEPSEEK_API_KEY", "")
    if not api_key:
        return ""
    try:
        import urllib.request
        import json

        req_body = json.dumps({
            "model": "deepseek-chat",
            "messages": [
                {"role": "system", "content": "你是医院知识库助手。必须基于给定参考资料回答，不得编造。若资料不足，明确说'根据现有知识库无法回答'。"},
                {"role": "user", "content": prompt},
            ],
            "temperature": 0.3,
            "max_tokens": 800,
        }).encode("utf-8")

        req = urllib.request.Request(
            "https://api.deepseek.com/v1/chat/completions",
            data=req_body,
            headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"},
        )
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return data["choices"][0]["message"]["content"].strip()
    except Exception as e:
        print(f"[RAG] DeepSeek 调用失败: {e}")
        return ""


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

    if not chunks:
        return {
            "query": query,
            "answer": "知识库中没有检索到相关内容，无法回答该问题。",
            "has_evidence": False,
            "mode": mode,
            "sources": [],
        }

    # 2. 构造上下文
    context = _build_context(chunks)

    # 3. 生成答案
    prompt = f"""请根据以下参考资料回答用户问题。要求：
1. 只使用参考资料中的信息，不要编造
2. 回答末尾用 [资料编号] 标注引用来源
3. 如果参考资料不足以回答，直接说明

参考资料：
{context}

用户问题：{query}"""

    answer = _call_deepseek(prompt)

    # 4. 无 LLM Key 时的降级：返回检索摘要
    llm_used = bool(answer)
    if not answer:
        answer = "（本地模式，未调用大模型）以下是知识库中检索到的相关内容：\n\n"
        for i, c in enumerate(chunks, 1):
            src = c.get("title") or c.get("filename") or "未知来源"
            answer += f"[资料{i}] {src}：{c['text'][:200]}...\n"

    # 5. 来源引用列表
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
        "has_evidence": True,
        "llm_used": llm_used,
        "mode": mode,
        "sources": sources,
    }
