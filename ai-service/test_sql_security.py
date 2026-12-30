"""SQL 安全校验器单元测试"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app.text2sql.engine import validate_sql, SqlValidationError

passed = 0
failed = 0

def check(name, sql, should_pass, expect_error=None):
    global passed, failed
    try:
        result = validate_sql(sql)
        if should_pass:
            print("PASS: %s -> %s" % (name, result[:60]))
            passed += 1
        else:
            print("FAIL(应被拦截但通过): %s -> %s" % (name, result))
            failed += 1
    except SqlValidationError as e:
        if not should_pass:
            print("PASS: %s 拦截成功 (%s)" % (name, e))
            passed += 1
        else:
            print("FAIL(误拦): %s -> %s" % (name, e))
            failed += 1

# 正常查询应通过
check("正常SELECT", "SELECT * FROM visit LIMIT 10", True)
check("聚合查询", "SELECT dept_id, COUNT(*) FROM visit GROUP BY dept_id", True)
check("自动加LIMIT", "SELECT id FROM visit", True)

# 危险操作应拦截
check("INSERT拦截", "INSERT INTO visit VALUES(1)", False)
check("DELETE拦截", "DELETE FROM visit", False)
check("DROP拦截", "DROP TABLE visit", False)
check("UPDATE拦截", "UPDATE visit SET status=1", False)
check("多语句拦截", "SELECT 1; DROP TABLE visit", False)
check("UNION危险", "SELECT * FROM visit UNION SELECT * FROM patient", True)  # UNION 本身是 SELECT
check("sleep函数", "SELECT pg_sleep(10)", False)
check("非白名单表", "SELECT * FROM sys_user", False)
check("写关键字into", "SELECT * INTO newtable FROM visit", False)

print()
print("通过: %d, 失败: %d" % (passed, failed))
sys.exit(0 if failed == 0 else 1)
