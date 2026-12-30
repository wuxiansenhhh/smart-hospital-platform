"""创建 hospital 业务库 + 授权 hospital_ro 只读访问"""
import os
import psycopg2
from psycopg2.extensions import ISOLATION_LEVEL_AUTOCOMMIT

# 读 .env
env = {}
env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
with open(env_path, encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip()

conn = psycopg2.connect(host="localhost", port=5432, dbname="postgres",
                         user="postgres", password=env["POSTGRES_ADMIN_PASSWORD"])
conn.set_isolation_level(ISOLATION_LEVEL_AUTOCOMMIT)
cur = conn.cursor()

# 1. 创建 hospital 业务库
try:
    cur.execute("CREATE DATABASE hospital;")
    print("创建 hospital 库: OK")
except Exception as e:
    print(f"hospital 库已存在: {str(e)[:50]}")

# 2. 授权 hospital_ro 连接 hospital
cur.execute("GRANT CONNECT ON DATABASE hospital TO hospital_ro;")
print("已授权 hospital_ro 连接 hospital 库")

# 3. 授权 rag_owner 也能访问（可选）
cur.execute("GRANT ALL PRIVILEGES ON DATABASE hospital TO postgres;")
cur.close()
conn.close()
print("完成")
