﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿﻿# 停止开发模式下的所有服务
Write-Host "停止智慧医院服务..." -ForegroundColor Yellow

# 按端口找进程并停止
$ports = @(5173, 8080, 8000)
foreach ($port in $ports) {
    $conns = Get-NetTCPConnection -LocalPort $port -ErrorAction SilentlyContinue
    if ($conns) {
        $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($procId in $pids) {
            try {
                Stop-Process -Id $procId -Force -ErrorAction Stop
                Write-Host "  端口 $port 进程 $procId 已停止" -ForegroundColor Green
            } catch {
                Write-Host "  端口 $port 进程 $procId 停止失败（可能权限不足）" -ForegroundColor Red
            }
        }
    } else {
        Write-Host "  端口 $port 无进程" -ForegroundColor Gray
    }
}
Write-Host "完成" -ForegroundColor Cyan
