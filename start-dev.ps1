# =====================================================================
# 智慧医院信息系统 - 一键启动脚本（开发模式：后端 + AI 服务 + 前端）
# =====================================================================
# 用法：
#   1. 先复制 ai-service/.env.example 为 ai-service/.env 并填入真实值
#   2. 设置 JWT_SECRET 环境变量（至少32字符）
#   3. powershell -ExecutionPolicy Bypass -File start-dev.ps1
# ---------------------------------------------------------------------

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

# JWT 密钥（缺失时后端会拒绝启动）。生产/部署时请改为从环境变量注入。
if (-not $env:JWT_SECRET) {
    $env:JWT_SECRET = "dev-only-jwt-secret-change-me-please-32-chars-minimum-2026"
    Write-Host "[注意] 未检测到 JWT_SECRET，已使用开发占位值（仅限本地演示，勿用于部署）" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "========== 智慧医院信息系统 · 开发模式启动 ==========" -ForegroundColor Cyan
Write-Host ""

# 启动后端（Spring Boot + H2 内嵌数据库，免安装）
Write-Host "[1/3] 启动后端 (Spring Boot, http://localhost:8080)..." -ForegroundColor Yellow
$backend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "mvn -f `"$root\backend\pom.xml`" spring-boot:run" -PassThru -WindowStyle Minimized
Start-Sleep -Seconds 2

# 启动 AI 服务（FastAPI，端口 8002）
Write-Host "[2/3] 启动 AI 服务 (FastAPI, http://localhost:8002)..." -ForegroundColor Yellow
$aiPython = "$root\ai-service\.venv310\Scripts\python.exe"
$ai = Start-Process -FilePath $aiPython -ArgumentList "rag_main.py" -WorkingDirectory "$root\ai-service" -PassThru -WindowStyle Minimized

# 启动前端（Vite，端口 5173）
Write-Host "[3/3] 启动前端 (Vite, http://localhost:5173)..." -ForegroundColor Yellow
$frontend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "npm.cmd run dev" -WorkingDirectory "$root\frontend" -PassThru -WindowStyle Minimized

Start-Sleep -Seconds 3
Write-Host ""
Write-Host "========================================================" -ForegroundColor Cyan
Write-Host "服务启动中（后端约需 30-50 秒完成初始化）" -ForegroundColor Green
Write-Host "   前端：    http://localhost:5173" -ForegroundColor White
Write-Host "   后端 API：http://localhost:8080" -ForegroundColor White
Write-Host "   Swagger： http://localhost:8080/swagger-ui.html" -ForegroundColor White
Write-Host "   AI 服务： http://localhost:8002/docs" -ForegroundColor White
Write-Host "   H2 控制台：http://localhost:8080/h2-console" -ForegroundColor White
Write-Host ""
Write-Host "停止服务：运行 stop-dev.ps1，或关闭弹出的窗口" -ForegroundColor Gray
Write-Host "========================================================" -ForegroundColor Cyan
