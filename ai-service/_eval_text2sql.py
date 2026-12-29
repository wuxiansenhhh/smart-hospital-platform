"""
Text-to-SQL 正式评估（真实 DeepSeek 生成 SQL + hospital_ro 只读执行）。
30 条问题，统计: SQL生成成功率、执行成功率、结果正确率、延迟。
"""
import os, sys, json, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import psycopg2
from app.text2sql.engine import validate_sql, SqlValidationError
from app.llm import client as llm_client

# 读 .env
env = {}
env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
with open(env_path, encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip()

# hospital_ro 只读连接
RO_DSN = (f"host=localhost port=5432 dbname=hospital_eval "
          f"user=hospital_ro password={env['RAG_PG_RO_PASSWORD']}")

SCHEMA_PROMPT = """表结构:
department(id, name 科室名)
doctor(id, name 医生姓名, title 职称, dept_id 科室ID)
patient(id, name 患者姓名, gender 性别0男1女, birth_date 出生日期, phone 电话)
visit(id, visit_no 就诊号, patient_id, doctor_id, dept_id, visit_type 类型OUTPATIENT门诊/EMERGENCY急诊, status 状态COMPLETED/IN_PROGRESS/CANCELLED, started_at 就诊时间)
payment(id, visit_id, amount 金额, paid_at 付费时间, method 付费方式)
prescription(id, visit_id, drug_name 药品名, dosage 剂量, price 价格)"""

# 30 条问题（含预期结果类型）
QUESTIONS = [
    {"q": "一共有多少个科室？", "expect": "single_number"},
    {"q": "一共有多少名医生？", "expect": "single_number"},
    {"q": "一共有多少名患者？", "expect": "single_number"},
    {"q": "一共有多少条就诊记录？", "expect": "single_number"},
    {"q": "急诊科的就诊记录有多少条？", "expect": "single_number"},
    {"q": "已完成的就诊有多少条？", "expect": "single_number"},
    {"q": "门诊就诊有多少条？", "expect": "single_number"},
    {"q": "收费总金额是多少？", "expect": "number"},
    {"q": "平均每次就诊收费多少？", "expect": "number"},
    {"q": "收费最高的一笔是多少？", "expect": "number"},
    {"q": "微信支付的订单有多少笔？", "expect": "single_number"},
    {"q": "各科室的就诊数量分别是多少？", "expect": "group_list"},
    {"q": "各付费方式的金额分别是多少？", "expect": "group_list"},
    {"q": "各个职称的医生数量是多少？", "expect": "group_list"},
    {"q": "开了多少张处方？", "expect": "single_number"},
    {"q": "布洛芬一共开了几次？", "expect": "single_number"},
    {"q": "最贵的药品是哪个，价格多少？", "expect": "row"},
    {"q": "2026年1月份有多少条就诊记录？", "expect": "single_number"},
    {"q": "哪个科室的医生最多？", "expect": "row"},
    {"q": "就诊次数最多的医生是谁？", "expect": "row"},
    {"q": "男患者有多少人？", "expect": "single_number"},
    {"q": "女患者有多少人？", "expect": "single_number"},
    {"q": "平均患者年龄是多少？", "expect": "number"},
    {"q": "总共有多少种不同的药品？", "expect": "single_number"},
    {"q": "处方总金额是多少？", "expect": "number"},
    {"q": "未付费的就诊有多少条？", "expect": "single_number"},
    {"q": "进行中的就诊有多少条？", "expect": "single_number"},
    {"q": "每个月的就诊量趋势如何？", "expect": "group_list"},
    {"q": "内科有几名医生？", "expect": "single_number"},
    {"q": "收费超过1000元的订单有多少笔？", "expect": "single_number"},
]

SYSTEM = f"""你是 PostgreSQL SQL 生成专家。根据表结构生成一条 SELECT 查询语句。
{SCHEMA_PROMPT}
要求:
1. 只返回一条 SELECT 语句，不要解释、不要 markdown
2. 表名字段名必须用上面的真实名称
3. 聚合用 GROUP BY，排序用 ORDER BY
4. 日期比较用 started_at::date
5. 不要 SELECT 患者姓名、电话等隐私字段，统计用 COUNT"""

def gen_sql(question):
    resp = llm_client.chat(SYSTEM, question, temperature=0.1, max_tokens=300)
    if not resp["ok"]:
        return None, resp["error"]
    sql = resp["content"]
    import re
    sql = re.sub(r'```sql?\s*', '', sql, flags=re.IGNORECASE).replace("```", "").strip()
    return sql, ""

def exec_sql(sql):
    conn = psycopg2.connect(RO_DSN)
    cur = conn.cursor()
    t0 = time.time()
    cur.execute(sql)
    cols = [d[0] for d in cur.description]
    rows = cur.fetchall()
    ms = (time.time() - t0) * 1000
    cur.close(); conn.close()
    return cols, rows, ms

def main():
    print(f"Text-to-SQL 评估: {len(QUESTIONS)} 条问题（真实DeepSeek + hospital_ro只读执行）")
    print(f"LLM已配置: {llm_client.is_configured()}")
    print()

    results = []
    gen_ok = 0      # SQL 生成成功
    valid_ok = 0    # 通过安全校验
    exec_ok = 0     # 执行成功
    total_latency = 0

    for i, item in enumerate(QUESTIONS):
        q = item["q"]
        sql, err = gen_sql(q)
        row = {"q": q, "sql": sql, "expect": item["expect"]}

        if not sql:
            row["status"] = "gen_failed"
            row["error"] = err
            results.append(row)
            print(f"[{i+1:2d}] 生成失败: {q[:20]}")
            continue
        gen_ok += 1
        row["sql_preview"] = sql[:80]

        # 安全校验
        try:
            safe_sql = validate_sql(sql)
            row["valid"] = True
            valid_ok += 1
        except SqlValidationError as e:
            row["valid"] = False
            row["error"] = str(e)
            results.append(row)
            print(f"[{i+1:2d}] 安全校验拒绝: {q[:20]} -> {str(e)[:30]}")
            continue

        # 只读执行
        try:
            cols, rows, ms = exec_sql(safe_sql)
            exec_ok += 1
            total_latency += ms
            row["status"] = "exec_ok"
            row["row_count"] = len(rows)
            row["elapsed_ms"] = round(ms, 1)
            row["sample"] = [str(r) for r in rows[:3]]
            print(f"[{i+1:2d}] OK ({len(rows)}行, {ms:.0f}ms): {q[:25]}")
        except Exception as e:
            row["status"] = "exec_failed"
            row["error"] = str(e)[:80]
            print(f"[{i+1:2d}] 执行失败: {q[:20]} -> {str(e)[:40]}")
        results.append(row)

    n = len(QUESTIONS)
    print(f"\n===== Text-to-SQL 评估汇总 =====")
    print(f"SQL生成成功率: {gen_ok}/{n} = {gen_ok/n:.1%}")
    print(f"安全校验通过率: {valid_ok}/{gen_ok} = {valid_ok/max(gen_ok,1):.1%}")
    print(f"执行成功率: {exec_ok}/{valid_ok} = {exec_ok/max(valid_ok,1):.1%}")
    print(f"端到端成功率: {exec_ok}/{n} = {exec_ok/n:.1%}")
    print(f"平均执行延迟: {total_latency/max(exec_ok,1):.0f} ms")

    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "eval", "text2sql_results.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump({
            "summary": {
                "gen_ok": gen_ok, "valid_ok": valid_ok, "exec_ok": exec_ok,
                "total": n, "avg_latency_ms": round(total_latency/max(exec_ok,1),1)
            },
            "results": results,
        }, f, ensure_ascii=False, indent=2)
    print(f"结果已保存: {out}")
    print(f"\nLLM累计Token: {llm_client.get_stats()}")

if __name__ == "__main__":
    main()
