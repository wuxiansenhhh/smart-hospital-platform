"""
数据治理验收：在 hospital_eval 库跑真实规则引擎，统计检出率。
已知植入问题：phone缺失5条, name重复(含自然重复), birth_date异常2条, name空2条
"""
import os, sys, time
import psycopg2

env = {}
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env"), encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip()

conn = psycopg2.connect(host="localhost", port=5432, dbname="hospital_eval",
                        user="postgres", password=env["POSTGRES_ADMIN_PASSWORD"])
conn.autocommit = True
cur = conn.cursor()

print("=== 数据治理规则引擎实测 ===")
t0 = time.time()

# 规则1: 完整性 - phone 缺失
cur.execute("SELECT COUNT(*) FROM patient WHERE phone IS NULL")
phone_null = cur.fetchone()[0]

# 规则2: 唯一性 - name 重复组
cur.execute("""SELECT COUNT(*) FROM (SELECT name FROM patient WHERE name IS NOT NULL AND name<>''
               GROUP BY name HAVING COUNT(*)>1) t""")
name_dup_groups = cur.fetchone()[0]

# 规则3: 有效性 - birth_date 异常 (< 1900)
cur.execute("SELECT COUNT(*) FROM patient WHERE birth_date < '1900-01-01'")
birth_abnormal = cur.fetchone()[0]

# 规则4: 完整性 - name 空
cur.execute("SELECT COUNT(*) FROM patient WHERE name='' OR name IS NULL")
name_empty = cur.fetchone()[0]

elapsed = (time.time() - t0) * 1000

cur.execute("SELECT COUNT(*) FROM patient")
total = cur.fetchone()[0]

print(f"\n扫描耗时: {elapsed:.1f} ms")
print(f"扫描总行数: {total}")
print(f"\n--- 规则检出结果 ---")
print(f"完整性 phone缺失: {phone_null} 行 (预期植入5)")
print(f"唯一性 name重复组: {name_dup_groups} 组 (含自然重复)")
print(f"有效性 birth_date异常: {birth_abnormal} 行 (预期植入2)")
print(f"完整性 name空值: {name_empty} 行 (预期植入2)")

issues = phone_null + name_dup_groups + birth_abnormal + name_empty
score = max(0, 100 - 100.0 * issues / total)
print(f"\n--- 质量评分 ---")
print(f"检出问题总行数: {issues}")
print(f"数据质量评分: {score:.1f} / 100")

# 脱敏验证
print(f"\n--- 脱敏验证 ---")
cur.execute("SELECT name, phone FROM patient WHERE id=10")
name, phone = cur.fetchone()
def mask_name(n): return n[0] + "*"*(len(n)-1) if n and len(n)>1 else n
def mask_phone(p): return p[:3]+"****"+p[-4:] if p and len(p)>=7 else "***"
print(f"姓名 {name} -> {mask_name(name)}")
print(f"电话 {phone} -> {mask_phone(phone)}")

cur.close(); conn.close()
print("\n=== 数据治理验收完成 ===")
