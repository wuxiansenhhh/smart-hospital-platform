"""
在 hospital_eval 库建核心业务表 + 插演示数据（固定随机种子，可复现）。
供 Text-to-SQL 评估使用，独立于生产数据。
"""
import os
import random
import psycopg2
from psycopg2.extensions import ISOLATION_LEVEL_AUTOCOMMIT
from datetime import date, datetime, timedelta

random.seed(42)  # 固定种子

# 读 .env
env = {}
env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
with open(env_path, encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip()

conn = psycopg2.connect(
    host="localhost", port=5432, dbname="hospital_eval",
    user="postgres", password=env["POSTGRES_ADMIN_PASSWORD"]
)
conn.set_isolation_level(ISOLATION_LEVEL_AUTOCOMMIT)
cur = conn.cursor()

# 1. 建表
DDL = [
    """CREATE TABLE IF NOT EXISTS department (
        id SERIAL PRIMARY KEY, name VARCHAR(32) UNIQUE NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS doctor (
        id SERIAL PRIMARY KEY, name VARCHAR(64) NOT NULL,
        title VARCHAR(16), dept_id INTEGER REFERENCES department(id))""",
    """CREATE TABLE IF NOT EXISTS patient (
        id SERIAL PRIMARY KEY, name VARCHAR(64) NOT NULL,
        gender INTEGER, birth_date DATE, phone VARCHAR(20))""",
    """CREATE TABLE IF NOT EXISTS visit (
        id SERIAL PRIMARY KEY, visit_no VARCHAR(32) UNIQUE NOT NULL,
        patient_id INTEGER REFERENCES patient(id),
        doctor_id INTEGER REFERENCES doctor(id),
        dept_id INTEGER REFERENCES department(id),
        visit_type VARCHAR(16), status VARCHAR(16),
        started_at TIMESTAMP)""",
    """CREATE TABLE IF NOT EXISTS payment (
        id SERIAL PRIMARY KEY, visit_id INTEGER REFERENCES visit(id),
        amount NUMERIC(10,2), paid_at TIMESTAMP, method VARCHAR(16))""",
    """CREATE TABLE IF NOT EXISTS prescription (
        id SERIAL PRIMARY KEY, visit_id INTEGER REFERENCES visit(id),
        drug_name VARCHAR(64), dosage VARCHAR(32), price NUMERIC(10,2))""",
]
for d in DDL:
    cur.execute(d)
print("建表完成: department/doctor/patient/visit/payment/prescription")

# 2. 插演示数据
DEPARTMENTS = ["内科", "外科", "儿科", "妇产科", "骨科", "急诊科"]
DOCTORS = [("张伟", "主任医师"), ("李娜", "副主任医师"), ("王强", "主治医师"),
           ("刘洋", "住院医师"), ("陈静", "主任医师"), ("赵磊", "主治医师")]
NAMES = ["小明", "小红", "李强", "王芳", "赵军", "孙丽", "周杰", "吴敏", "郑华", "钱燕",
         ("冯刚",), ("褚卫",), ("卫青",), ("蒋红",), ("沈勇",), ("韩梅",)]

# 科室
cur.execute("TRUNCATE department, doctor, patient, visit, payment, prescription RESTART IDENTITY CASCADE")
dept_ids = {}
for d in DEPARTMENTS:
    cur.execute("INSERT INTO department(name) VALUES(%s) RETURNING id", (d,))
    dept_ids[d] = cur.fetchone()[0]

# 医生
doc_ids = []
for i, (name, title) in enumerate(DOCTORS):
    dept = DEPARTMENTS[i % len(DEPARTMENTS)]
    cur.execute("INSERT INTO doctor(name, title, dept_id) VALUES(%s,%s,%s) RETURNING id",
                (name, title, dept_ids[dept]))
    doc_ids.append(cur.fetchone()[0])

# 患者（60人）
pat_ids = []
for i in range(60):
    name = NAMES[i % len(NAMES)][0] if isinstance(NAMES[i % len(NAMES)], tuple) else NAMES[i % len(NAMES)]
    gender = i % 2
    birth = date(1960 + (i % 60), (i % 12) + 1, (i % 27) + 1)
    phone = "139%08d" % i
    cur.execute("INSERT INTO patient(name, gender, birth_date, phone) VALUES(%s,%s,%s,%s) RETURNING id",
                (name, gender, birth, phone))
    pat_ids.append(cur.fetchone()[0])

# 就诊记录（200条）
visit_types = ["OUTPATIENT", "OUTPATIENT", "OUTPATIENT", "EMERGENCY"]
statuses = ["COMPLETED", "COMPLETED", "IN_PROGRESS", "CANCELLED"]
visit_ids = []
base_date = datetime(2026, 1, 1)
for i in range(200):
    pat = random.choice(pat_ids)
    doc = random.choice(doc_ids)
    dept = random.choice(list(dept_ids.values()))
    vt = random.choice(visit_types)
    st = random.choice(statuses)
    started = base_date + timedelta(days=random.randint(0, 280), hours=random.randint(8, 17))
    vno = "V2026%05d" % i
    cur.execute("""INSERT INTO visit(visit_no, patient_id, doctor_id, dept_id, visit_type, status, started_at)
                   VALUES(%s,%s,%s,%s,%s,%s,%s) RETURNING id""",
                (vno, pat, doc, dept, vt, st, started))
    visit_ids.append(cur.fetchone()[0])

# 收费记录
methods = ["CASH", "WECHAT", "ALIPAY", "INSURANCE"]
for vid in visit_ids:
    if random.random() > 0.2:
        amount = round(random.uniform(50, 2000), 2)
        method = random.choice(methods)
        paid = base_date + timedelta(days=random.randint(0, 280))
        cur.execute("INSERT INTO payment(visit_id, amount, paid_at, method) VALUES(%s,%s,%s,%s)",
                    (vid, amount, paid, method))

# 处方
DRUGS = ["布洛芬", "阿莫西林", "感冒灵", "创可贴", "维生素C"]
for vid in visit_ids:
    if random.random() > 0.5:
        drug = random.choice(DRUGS)
        price = round(random.uniform(5, 80), 2)
        cur.execute("INSERT INTO prescription(visit_id, drug_name, dosage, price) VALUES(%s,%s,%s,%s)",
                    (vid, drug, "1片/日", price))

# 3. 授权 hospital_ro 只读
cur.execute("GRANT SELECT ON ALL TABLES IN SCHEMA public TO hospital_ro;")
print("已授权 hospital_ro 只读")

# 4. 统计
for t in ["department", "doctor", "patient", "visit", "payment", "prescription"]:
    cur.execute(f"SELECT COUNT(*) FROM {t}")
    print(f"  {t}: {cur.fetchone()[0]} 行")

cur.close()
conn.close()
print("\n=== hospital_eval 评估库准备完成 ===")
