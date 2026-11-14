﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿# =====================================================================
# 智慧医院信息系统 - Docker 一键启动
# =====================================================================
# 用法：
#   powershell -ExecutionPolicy Bypass -File docker-up.ps1
# ---------------------------------------------------------------------

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host ""
Write-Host "========== Docker Compose 启动 ==========" -ForegroundColor Cyan
Write-Host ""

# 检查 Docker
$dockerExe = "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin\docker.exe"
if (-not (Test-Path $dockerExe)) { $dockerExe = "docker" }
try { & $dockerExe info | Out-Null } catch {
    Write-Host "❌ Docker 未运行，请先启动 Docker Desktop" -ForegroundColor Red
    Write-Host "   等待 Docker Desktop 启动..." -ForegroundColor Yellow
    $ddExe = "$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe"
    if (Test-Path $ddExe) { Start-Process $ddExe; Start-Sleep -Seconds 30 }
    & $dockerExe info | Out-Null
}

# 构建并启动
Write-Host "[1/2] 构建镜像并启动服务（首次约 5-10 分钟）..." -ForegroundColor Yellow
Push-Location $root
& $dockerExe compose up -d --build
if ($LASTEXITCODE -ne 0) {
    Write-Host "❌ 构建失败" -ForegroundColor Red
    Pop-Location; exit 1
}
Pop-Location

Write-Host ""
Write-Host "[2/2] 等待服务健康..." -ForegroundColor Yellow
$services = @("postgres","redis","ai-service","backend","frontend")
foreach ($svc in $services) {
    $maxWait = 60; $waited = 0
    while ($waited -lt $maxWait) {
        $status = & $dockerExe inspect --format='{{.State.Health.Status}}' "hospital-$svc" 2>$null
        if ($status -eq "healthy") {
            Write-Host "  ✅ $svc 健康" -ForegroundColor Green; break
        }
        Start-Sleep -Seconds 3; $waited += 3
        if ($waited % 15 -eq 0) { Write-Host "  ...等待 $svc ($($waited)s)" -ForegroundColor Gray }
    }
    if ($status -ne "healthy" -and $svc -ne "frontend") {
        Write-Host "  ⚠️ $svc 状态： $status" -ForegroundColor Yellow
    }
}

Write-Host ""
Write-Host "========================================================" -ForegroundColor Cyan
Write-Host "✅ Docker 服务全部启动" -ForegroundColor Green
Write-Host "   前端：    http://localhost" -ForegroundColor White
Write-Host "   后端 API：http://localhost:8080" -ForegroundColor White
Write-Host "   Swagger： http://localhost:8080/swagger-ui.html" -ForegroundColor White
Write-Host "   AI 服务： http://localhost:8000/docs" -ForegroundColor White
Write-Host "   PG：      localhost:5432 (hospital/hospital123)" -ForegroundColor White
Write-Host "   Redis：   localhost:6379" -ForegroundColor White
Write-Host ""
Write-Host "查看日志：  docker compose logs -f" -ForegroundColor Gray
Write-Host "停止服务：  docker compose down" -ForegroundColor Gray
Write-Host "========================================================" -ForegroundColor Cyan
