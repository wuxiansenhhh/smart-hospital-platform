# 本文件用于设置本项目的开发环境变量（仅在当前 Shell 会话生效）
# 在 PowerShell 中执行：. .\env.ps1
# 让 npm/maven/pip/temp 全部落 D 盘

$env:TEMP = "D:\cache\temp"
$env:TMP = "D:\cache\temp"
$env:MAVEN_OPTS = "-Dmaven.repo.local=D:\cache\maven"
$env:PIP_CACHE_DIR = "D:\cache\pip"
$env:npm_config_cache = "D:\cache\npm"

Write-Host "环境变量已设置：" -ForegroundColor Green
Write-Host "  TEMP    = $env:TEMP"
Write-Host "  TMP     = $env:TMP"
Write-Host "  MAVEN_OPTS = $env:MAVEN_OPTS"
Write-Host "  PIP_CACHE_DIR = $env:PIP_CACHE_DIR"
Write-Host "  npm_config_cache = $env:npm_config_cache"
