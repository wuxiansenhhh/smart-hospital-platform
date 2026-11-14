﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿# =====================================================================
# 智慧医院信息系统 - 一键启动脚本（开发模式：本地后端+前端+AI 服务）
# =====================================================================
# 用法：
#   powershell -ExecutionPolicy Bypass -File start-dev.ps1
# ---------------------------------------------------------------------

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

# 引入 D 盘工具环境
$envTools = "D:\Tools\env-tools.ps1"
if (Test-Path $envTools) {
    . $envTools
}

Write-Host ""
Write-Host "========== 智慧医院信息系统 · 开发模式启动 ==========" -ForegroundColor Cyan
Write-Host ""

# 启动后端（Spring Boot + H2 内嵌数据库，免安装）
Write-Host "[1/3] 启动后端 (Spring Boot, http://localhost:8080)..." -ForegroundColor Yellow
$backend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "mvn -f `"$root\backend\pom.xml`" spring-boot:run" -PassThru -WindowStyle Minimized
Start-Sleep -Seconds 2

# 启动 AI 服务
Write-Host "[2/3] 启动 AI 服务 (FastAPI, http://localhost:8000)..." -ForegroundColor Yellow
$ai = Start-Process -FilePath "D:\Tools\python39\python.exe" -ArgumentList "-m", "uvicorn", "main:app", "--reload", "--port", "8000" -WorkingDirectory "$root\ai-service" -PassThru -WindowStyle Minimized

# 启动前端
Write-Host "[3/3] 启动前端 (Vite, http://localhost:5173)..." -ForegroundColor Yellow
$frontend = Start-Process -FilePath "cmd.exe" -ArgumentList "/c", "npm.cmd run dev" -WorkingDirectory "$root\frontend" -PassThru -WindowStyle Minimized

Start-Sleep -Seconds 3
Write-Host ""
Write-Host "========================================================" -ForegroundColor Cyan
Write-Host "✅ 服务已启动" -ForegroundColor Green
Write-Host "   前端：    http://localhost:5173" -ForegroundColor White
Write-Host "   后端 API：http://localhost:8080" -ForegroundColor White
Write-Host "   Swagger： http://localhost:8080/swagger-ui.html" -ForegroundColor White
Write-Host "   AI 服务： http://localhost:8000/docs" -ForegroundColor White
Write-Host "   H2 控制台：http://localhost:8080/h2-console" -ForegroundColor White
Write-Host ""
Write-Host "停止服务：运行 stop-dev.ps1，或关闭弹出的三个窗口" -ForegroundColor Gray
Write-Host "========================================================" -ForegroundColor Cyan
