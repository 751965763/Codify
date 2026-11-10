<#
.SYNOPSIS
    ShellForge 一键启动脚本（开发环境）。

.DESCRIPTION
    1. 检查 MySQL 是否可连接（localhost:3306）；
    2. 后台启动后端 Spring Boot（mvnw spring-boot:run，profile=dev）；
    3. 前台启动前端 Vite（web-naive，port 5173）；
    4. 脚本退出时清理后端进程。
#>

$ErrorActionPreference = 'Stop'

# ====================== 颜色输出辅助 ======================
function Write-Info($msg) {
    Write-Host "[ShellForge] " -ForegroundColor Cyan -NoNewline
    Write-Host $msg
}
function Write-Success($msg) {
    Write-Host "[ShellForge] " -ForegroundColor Cyan -NoNewline
    Write-Host $msg -ForegroundColor Green
}
function Write-Warn($msg) {
    Write-Host "[ShellForge] " -ForegroundColor Cyan -NoNewline
    Write-Host $msg -ForegroundColor Yellow
}
function Write-ErrorMsg($msg) {
    Write-Host "[ShellForge] " -ForegroundColor Cyan -NoNewline
    Write-Host $msg -ForegroundColor Red
}

# ====================== 路径定义 ======================
$RootDir   = $PSScriptRoot
$BuildDir  = Join-Path $RootDir 'frontend' 'apps' 'web-naive'
$BackendLog = Join-Path $RootDir 'shellforge-dev-backend.log'

# ====================== 1. 检查 MySQL ======================
Write-Info "正在检查 MySQL 连接 (localhost:3306) ..."
$mysqlOk = $false
try {
    $tcp = New-Object System.Net.Sockets.TcpClient
    $async = $tcp.BeginConnect('localhost', 3306, $null, $null)
    $wait = $async.AsyncWaitHandle.WaitOne(3000)
    if ($wait) {
        $tcp.EndConnect($async)
        $mysqlOk = $true
    }
    $tcp.Close()
} catch {
    $mysqlOk = $false
}

if (-not $mysqlOk) {
    Write-ErrorMsg "无法连接到 MySQL (localhost:3306)。"
    Write-Warn "请先启动 MySQL 服务（如：net start mysql 或启动本地 Docker 容器），然后重新运行本脚本。"
    Read-Host "按回车键退出"
    exit 1
}
Write-Success "MySQL 连接正常。"

# ====================== 2. 启动后端 ======================
Write-Info "正在后台启动后端 (profile=dev) ..."
$mvnw = Join-Path $RootDir 'mvnw'
if (-not (Test-Path $mvnw)) {
    Write-ErrorMsg "未找到 mvnw，请确认在 ShellForge 根目录下运行本脚本。"
    exit 1
}

$backendProc = Start-Process -FilePath $mvnw `
    -ArgumentList 'spring-boot:run','-Dspring-boot.run.profiles=dev' `
    -WorkingDirectory $RootDir `
    -RedirectStandardOutput $BackendLog `
    -RedirectStandardError  $BackendLog `
    -PassThru `
    -NoNewWindow

Write-Info "后端进程 PID = $($backendProc.Id)，日志写入：$BackendLog"

# 等待后端就绪（日志出现 Started ShellForgeApplication）
$started = $false
$deadline = (Get-Date).AddMinutes(5)
Write-Info "等待后端就绪（最长 5 分钟）..."
while ((Get-Date) -lt $deadline) {
    if ($backendProc.HasExited) {
        Write-ErrorMsg "后端进程意外退出。请查看日志：$BackendLog"
        exit 1
    }
    if (Test-Path $BackendLog) {
        $content = Get-Content $BackendLog -Raw -ErrorAction SilentlyContinue
        if ($content -match 'Started ShellForgeApplication') {
            $started = $true
            break
        }
    }
    Start-Sleep -Seconds 3
}

if (-not $started) {
    Write-ErrorMsg "后端在限定时间内未就绪，请查看日志：$BackendLog"
    Write-Warn "将终止后端进程。"
    try { $backendProc.Kill() } catch {}
    exit 1
}
Write-Success "后端已就绪。"

# ====================== 3. 注册退出清理 ======================
Register-EngineEvent -SourceIdentifier PowerShell.Exiting -Action {
    if ($backendProc -and -not $backendProc.HasExited) {
        try { $backendProc.Kill() } catch {}
    }
} | Out-Null

# 前台 Ctrl+C 时一并清理
$null = Register-ObjectEvent -InputObject ([Console]) -EventName CancelKeyPress -Action {
    if ($backendProc -and -not $backendProc.HasExited) {
        try { $backendProc.Kill() } catch {}
    }
}

# ====================== 4. 启动前端（前台） ======================
Write-Info "正在前台启动前端 Vite (port 5173) ..."
Write-Warn "按 Ctrl+C 停止前端并清理后端进程。"
Write-Host ''

try {
    Set-Location $BuildDir
    npx vite --mode development --port 5173
} finally {
    if (-not $backendProc.HasExited) {
        Write-Info "正在清理后端进程 (PID=$($backendProc.Id)) ..."
        try { $backendProc.Kill() } catch {}
    }
    Write-Success "已停止。再见！"
}
