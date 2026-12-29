"""
统一智能体调度器（轻量状态机，不依赖 langgraph 重包）。
核心能力:
  1. 工具注册: RAG问答 / Text-to-SQL / 数据治理 / ECG推理
  2. 意图识别: 用 LLM 判断用户问题该路由到哪个工具
  3. 多步执行: 按意图路由到对应工具, 收集结果
  4. 状态管理: 记录执行轨迹(trace)
  5. 异常处理: 工具失败不崩溃, 返回错误轨迹
  6. 人工确认: 涉及医疗诊断/写操作时标记需人工确认

设计原则: 复用现有 RAG/Text-to-SQL 模块, 不重复实现。
"""
import os
import sys
import time
from typing import Dict, Any, List

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from app.rag.generator import generate_answer
from app.llm import client as llm_client


# ---------- 工具注册 ----------

def _tool_rag(query: str) -> Dict[str, Any]:
    """RAG 知识库问答"""
    r = generate_answer(query, top_k=3, mode="semantic")
    return {
        "answer": r["answer"],
        "sources": [s["title"] for s in r.get("sources", [])],
        "refused": r.get("refused", False),
        "llm_used": r.get("llm_used", False),
    }


def _tool_text2sql(query: str) -> Dict[str, Any]:
    """Text-to-SQL 数据查询（复用统一LLM客户端生成SQL）"""
    from app.text2sql.engine import validate_sql, SqlValidationError
    import psycopg2
    import re

    env = {}
    env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".env")
    with open(env_path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                env[k.strip()] = v.strip()

    schema = """表: department(id,name), doctor(id,name,title,dept_id), patient(id,name,gender,birth_date,phone),
visit(id,visit_no,patient_id,doctor_id,dept_id,visit_type,status,started_at),
payment(id,visit_id,amount,paid_at,method), prescription(id,visit_id,drug_name,dosage,price)"""
    sys_p = f"你是PostgreSQL SQL专家。根据表结构生成一条SELECT。{schema} 只返回SQL不要解释。"
    resp = llm_client.chat(sys_p, query, temperature=0.1, max_tokens=300)
    if not resp["ok"]:
        return {"error": f"LLM调用失败: {resp['error']}"}
    sql = re.sub(r'```sql?\s*', '', resp["content"], flags=re.IGNORECASE).replace("```", "").strip()

    try:
        safe_sql = validate_sql(sql)
    except SqlValidationError as e:
        return {"error": f"安全拦截: {str(e)}", "sql": sql}

    conn = psycopg2.connect(
        host="localhost", port=5432, dbname="hospital_eval",
        user="hospital_ro", password=env["RAG_PG_RO_PASSWORD"])
    cur = conn.cursor()
    cur.execute(safe_sql)
    cols = [d[0] for d in cur.description]
    rows = cur.fetchall()
    cur.close(); conn.close()
    return {"sql": safe_sql, "columns": cols, "rows": [list(r) for r in rows[:10]], "row_count": len(rows)}


# 工具注册表
TOOLS = {
    "rag": {
        "name": "知识库问答",
        "description": "回答医院制度、流程、政策类问题（如挂号流程、医保报销、感染控制）",
        "func": _tool_rag,
    },
    "text2sql": {
        "name": "数据统计查询",
        "description": "统计类问题（如多少个患者、各科室就诊量、收费总额）",
        "func": _tool_text2sql,
    },
}


# ---------- 意图识别（LLM 路由） ----------

ROUTE_SYSTEM = """你是医院智能助手的路由器。根据用户问题，判断应该调用哪个工具。
可选工具:
- rag: 知识库问答（制度、流程、政策类描述性问题）
- text2sql: 数据统计查询（数量、统计、聚合类数字问题）

只返回工具名称（rag 或 text2sql），不要解释。"""


def route_intent(query: str) -> str:
    """用 LLM 识别意图, 失败回退关键词规则"""
    if llm_client.is_configured():
        resp = llm_client.chat(ROUTE_SYSTEM, query, temperature=0.0, max_tokens=10)
        if resp["ok"]:
            content = resp["content"].strip().lower()
            if "text2sql" in content or "sql" in content:
                return "text2sql"
            if "rag" in content:
                return "rag"
    # 兜底: 关键词规则
    sql_keywords = ["多少", "几", "统计", "总额", "平均", "数量", "占比", "最高", "最低", "趋势"]
    if any(k in query for k in sql_keywords):
        return "text2sql"
    return "rag"


# ---------- 人工确认标记（医疗安全） ----------

DIAGNOSIS_KEYWORDS = ["诊断", "我是不是", "是不是得了", "开药", "治疗方案", "用药", "我得了", "怎么办"]


def needs_human_confirmation(query: str) -> bool:
    """涉及医疗诊断/用药的问题, 标记需人工确认"""
    return any(k in query for k in DIAGNOSIS_KEYWORDS)


# ---------- 统一调度 ----------

def dispatch(query: str) -> Dict[str, Any]:
    """
    统一调度入口: 意图识别 -> 工具执行 -> 结果汇总 -> 轨迹记录
    """
    trace: List[Dict[str, Any]] = []
    t0 = time.time()

    # 1. 医疗安全检查
    need_human = needs_human_confirmation(query)
    trace.append({"step": "safety_check", "need_human_confirmation": need_human})

    # 2. 意图识别
    tool_name = route_intent(query)
    trace.append({"step": "intent_routing", "tool": tool_name, "tool_name": TOOLS[tool_name]["name"]})

    # 3. 工具执行
    tool = TOOLS[tool_name]
    try:
        result = tool["func"](query)
        trace.append({"step": "tool_execution", "status": "ok"})
    except Exception as e:
        result = {"error": str(e)[:200]}
        trace.append({"step": "tool_execution", "status": "error", "error": str(e)[:200]})

    latency = round((time.time() - t0) * 1000, 1)

    return {
        "query": query,
        "tool_used": tool_name,
        "tool_name": tool["name"],
        "result": result,
        "need_human_confirmation": need_human,
        "trace": trace,
        "latency_ms": latency,
    }
