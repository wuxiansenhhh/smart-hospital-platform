"""
Text-to-SQL 模块
功能：Schema 元数据提取、SQL 生成、安全校验、只读执行
"""
import os
import re
import json
import time
from typing import List, Dict, Any, Optional


# ---------- 业务表白名单（可被 Text-to-SQL 访问） ----------
ALLOWED_TABLES = {
    "visit": "就诊记录（一次挂号接诊）",
    "appointment": "预约挂号",
    "patient": "患者基本信息",
    "doctor": "医生",
    "department": "科室",
    "bed": "床位",
    "medical_record": "病历",
    "prescription": "处方",
    "drug": "药品目录",
    "drug_stock": "药品库存",
    "lab_result": "检验结果",
    "payment": "收费记录",
    "charge_item": "费用明细",
    "inpatient_admission": "住院登记",
    "rehab_plan": "康复计划",
    "followup_task": "随访任务",
    "surgery": "手术记录",
    "supply": "物资目录",
    "supply_inventory": "物资库存",
    "hospital_event": "医院事件",
    "hospital_alert": "预警",
}

# ---------- 敏感字段黑名单（禁止出现在 SELECT） ----------
SENSITIVE_COLUMNS = {
    "patient": ["id_card", "phone", "address", "name"],  # 姓名/身份证/电话
}

# ---------- 禁止的 SQL 关键字 ----------
FORBIDDEN_KEYWORDS = [
    "insert", "update", "delete", "drop", "alter", "create", "truncate",
    "grant", "revoke", "exec", "execute", "call", "merge", "upsert",
    "copy", "load", "into", "outfile", "dumpfile",
]

# 危险函数
DANGEROUS_FUNCTIONS = [
    "xp_cmdshell", "pg_sleep", "sleep", "benchmark", "load_file",
    "extractvalue", "updatexml", "sys_eval", "system",
]


class SqlValidationError(Exception):
    """SQL 安全校验失败"""
    pass


def validate_sql(sql: str) -> str:
    """
    对生成的 SQL 做安全校验。
    仅允许单条 SELECT，禁止任何写操作/危险函数/多语句。
    """
    sql_clean = sql.strip().rstrip(";")

    # 1. 必须是 SELECT
    if not sql_clean.lower().startswith("select"):
        raise SqlValidationError("仅允许 SELECT 查询")

    # 2. 禁止多语句（去除注释后检测 ;）
    sql_no_comment = re.sub(r'--[^\n]*', '', sql_clean)
    sql_no_comment = re.sub(r'/\*.*?\*/', '', sql_no_comment, flags=re.DOTALL)
    if ";" in sql_no_comment:
        raise SqlValidationError("禁止多语句执行")

    # 3. 关键字黑名单
    sql_lower = sql_no_comment.lower()
    for kw in FORBIDDEN_KEYWORDS:
        # 用词边界匹配，避免误判
        if re.search(r'\b' + re.escape(kw) + r'\b', sql_lower):
            raise SqlValidationError(f"包含禁止关键字: {kw}")

    # 4. 危险函数
    for fn in DANGEROUS_FUNCTIONS:
        if re.search(r'\b' + re.escape(fn) + r'\s*\(', sql_lower):
            raise SqlValidationError(f"包含危险函数: {fn}")

    # 5. 表名白名单（提取 FROM/JOIN 后的表名）
    # 先剥离 EXTRACT(... FROM ...) 这类函数内的 FROM，避免误抓 AGE/EXTRACT 为表名
    sql_for_table = re.sub(r'extract\s*\([^)]*from[^)]*\)', '', sql_no_comment, flags=re.IGNORECASE)
    tables_used = re.findall(r'(?:from|join)\s+([a-zA-Z_][a-zA-Z0-9_]*)', sql_for_table)
    for t in tables_used:
        if t not in ALLOWED_TABLES:
            raise SqlValidationError(f"表 [{t}] 不在允许访问的白名单内")

    # 6. 敏感字段黑名单（禁止直接 SELECT 患者隐私字段）
    for table, cols in SENSITIVE_COLUMNS.items():
        for col in cols:
            # 匹配 SELECT 子句中直接出现该字段
            if re.search(r'\b' + re.escape(col) + r'\b', sql_no_comment):
                raise SqlValidationError(f"敏感字段 [{col}] 禁止查询（患者隐私保护）")

    # 7. 自动追加 LIMIT（如果没有）
    if not re.search(r'\blimit\s+\d+', sql_lower):
        sql_clean = sql_clean.rstrip() + " LIMIT 500"

    return sql_clean


def extract_schema(db_url: str, db_user: str, db_password: str) -> Dict[str, Any]:
    """
    从数据库 information_schema 提取白名单表结构。
    返回: {"tables": {"visit": {"columns": [{"name","type","comment"}]}}}
    """
    try:
        import psycopg2
    except ImportError:
        return {"tables": {}, "error": "psycopg2 未安装"}

    tables = {}
    try:
        conn = psycopg2.connect(db_url, db_user, db_password)
        cur = conn.cursor()
        for table in ALLOWED_TABLES:
            cur.execute("""
                SELECT column_name, data_type
                FROM information_schema.columns
                WHERE table_name = %s
                ORDER BY ordinal_position
            """, (table,))
            cols = [{"name": r[0], "type": r[1]} for r in cur.fetchall()]
            if cols:
                tables[table] = {
                    "comment": ALLOWED_TABLES[table],
                    "columns": cols,
                }
        cur.close()
        conn.close()
    except Exception as e:
        return {"tables": tables, "error": str(e)}

    return {"tables": tables}


def build_schema_prompt(schema: Dict[str, Any]) -> str:
    """把 schema 转成 LLM 的系统提示"""
    lines = []
    for table, info in schema.get("tables", {}).items():
        lines.append(f"表 {table}（{info['comment']}）:")
        col_str = ", ".join(f"{c['name']}({c['type']})" for c in info["columns"])
        lines.append(f"  字段: {col_str}")
    return "\n".join(lines)


def generate_sql_with_llm(question: str, schema_prompt: str) -> str:
    """
    调用 DeepSeek 生成 SQL。失败抛异常。
    """
    api_key = os.getenv("DEEPSEEK_API_KEY", "")
    if not api_key:
        raise RuntimeError("未配置 DEEPSEEK_API_KEY")

    import urllib.request

    system = f"""你是 SQL 生成专家。根据数据库表结构生成 PostgreSQL 查询语句。

可用表结构：
{schema_prompt}

要求：
1. 只返回一条 SELECT 语句，不要任何解释或 markdown 代码块
2. 表名和字段名必须使用上面列出的真实名称
3. 涉及"患者姓名"等隐私字段时，用匿名统计代替（如 COUNT 而不是 SELECT 具体姓名）
4. 日期过滤用 CURRENT_DATE 或 DATE() 函数
5. 需要聚合时用 GROUP BY"""

    req_body = json.dumps({
        "model": "deepseek-chat",
        "messages": [
            {"role": "system", "content": system},
            {"role": "user", "content": question},
        ],
        "temperature": 0.1,
        "max_tokens": 300,
    }).encode("utf-8")

    req = urllib.request.Request(
        "https://api.deepseek.com/v1/chat/completions",
        data=req_body,
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"},
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = json.loads(resp.read().decode("utf-8"))
        sql = data["choices"][0]["message"]["content"].strip()

    # 去除可能的 markdown 代码块
    sql = re.sub(r'```sql?\s*', '', sql, flags=re.IGNORECASE)
    sql = sql.replace("```", "").strip()
    return sql


def execute_query(sql: str, db_url: str, db_user: str, db_password: str) -> Dict[str, Any]:
    """
    只读执行 SQL，返回列名 + 行数据。
    """
    try:
        import psycopg2
    except ImportError:
        return {"columns": [], "rows": [], "error": "psycopg2 未安装"}

    try:
        conn = psycopg2.connect(db_url, db_user, db_password)
        cur = conn.cursor()
        t0 = time.time()
        cur.execute(sql)
        columns = [desc[0] for desc in cur.description]
        rows = cur.fetchall()
        elapsed_ms = round((time.time() - t0) * 1000, 1)
        cur.close()
        conn.close()
        return {
            "columns": columns,
            "rows": [[str(v) if v is not None else None for v in row] for row in rows[:500]],
            "row_count": len(rows),
            "elapsed_ms": elapsed_ms,
        }
    except Exception as e:
        return {"columns": [], "rows": [], "error": str(e)}
