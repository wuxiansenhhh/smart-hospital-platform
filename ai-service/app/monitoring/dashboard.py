"""
AI 监控与评估数据 API。
所有数据来自真实运行产生的统计, 不使用虚构指标。
"""
import os
import sys
import json
import time
from typing import Dict, Any

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from app.llm import client as llm_client


def get_llm_stats() -> Dict[str, Any]:
    """LLM 调用统计（真实运行数据）"""
    s = llm_client.get_stats()
    calls = s["total_calls"]
    success_rate = s["success_calls"] / calls if calls else 0
    avg_latency = s["total_latency_ms"] / calls if calls else 0
    return {
        "total_calls": calls,
        "success_calls": s["success_calls"],
        "fail_calls": s["fail_calls"],
        "success_rate": round(success_rate, 4),
        "total_prompt_tokens": s["total_prompt_tokens"],
        "total_completion_tokens": s["total_completion_tokens"],
        "total_tokens": s["total_prompt_tokens"] + s["total_completion_tokens"],
        "avg_latency_ms": round(avg_latency, 1),
        "model": llm_client.MODEL,
        "base_url": llm_client.BASE_URL,
        "configured": llm_client.is_configured(),
    }


def get_retrieval_eval() -> Dict[str, Any]:
    """RAG 检索评估结果（来自真实跑批的 JSON）"""
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "retrieval_results.json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return {"error": "检索评估结果不存在"}


def get_text2sql_eval() -> Dict[str, Any]:
    """Text-to-SQL 评估结果（来自真实跑批的 JSON）"""
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "text2sql_results.json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return {"error": "Text-to-SQL 评估结果不存在"}


def get_dashboard() -> Dict[str, Any]:
    """监控总览页聚合数据"""
    return {
        "llm": get_llm_stats(),
        "retrieval_eval": get_retrieval_eval(),
        "text2sql_eval": get_text2sql_eval(),
        "timestamp": time.strftime("%Y-%m-%d %H:%M:%S"),
    }
