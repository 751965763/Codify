<#
.SYNOPSIS
    Codify 停止并重启（含重建镜像），修复「改了代码但页面不生效」。

.DESCRIPTION
    根因：前端 dist 与后端 jar 是 COPY 进镜像的（Dockerfile.nginx / Dockerfile），
    不是挂载卷。build.ps1 只更新宿主机产物；docker compose up -d 不带 --build
    会复用旧镜像，宿主机上的新产物根本没进容器，所以页面还是旧的。

    本脚本流程：
      [1] 检查 Docker daemon
      [2] docker compose down（保留 mysql-data / app-upload 数据卷，绝不加 -v）
      [3] 重新执行 build.ps1 生成最新 dist + jar（可用 -SkipBuild 跳过）
      [4] 校验产物存在，避免把空前端 / 缺失 jar 打进镜像
      [5] docker compose build app nginx（关键步骤）
      [6] docker compose up -d，并校验容器内 index.html 与宿主机一致

.PARAMETER SkipBuild
    跳过 build.ps1。已手动执行过 build.ps1、只想重建镜像并重启时使用（更快）。

.PARAMETER NoCache
    docker compose build 追加 --no-cache。镜像层缓存可疑、hash 校验不一致时使用。

.PARAMETER StopOnly
    仅停止并移除容器，不重新构建、不启动。

.EXAMPLE
    .\restart.ps1
    .\restart.ps1 -SkipBuild
    .\restart.ps1 -NoCache
    .\restart.ps1 -StopOnly
#>
[CmdletBinding()]
param(
    [switch]$SkipBuild,
    [switch]$NoCache,
    [switch]$StopOnly
)

# 不能用 Stop：PowerShell 5.1 会把 native 命令的 stderr 包装成 NativeCommandError 中断脚本
# （build.ps1 / pnpm / docker 都可能往 stderr 写普通日志）
$ErrorActionPreference = "Continue"

$ROOT = $PSScriptRoot
if (-not $ROOT) { $ROOT = (Get-Location).Path }
Set-Location $ROOT

function Write-Step([string]$msg) {
    Write-Host ""
    Write-Host "==> $msg" -ForegroundColor Cyan
}

function Assert-Exit([string]$what) {
    if ($LASTEXITCODE -ne 0) {
        Write-Host "失败：$what (exit code $LASTEXITCODE)" -ForegroundColor Red
        exit 1
    }
}

Write-Host "Codify restart | 项目目录: $ROOT" -ForegroundColor Green
Write-Host "说明：dist / jar 是 COPY 进镜像的，不是挂载卷；up -d 不带 --build 会复用旧镜像。"

# ---------------------------------------------------------------- [1/6] Docker
Write-Step "[1/6] 检查 Docker daemon"
docker info 1>$null
Assert-Exit "Docker 未就绪，请先启动 Docker Desktop，等鲸鱼图标稳定后重试"

# ---------------------------------------------------------------- [2/6] 停止
Write-Step "[2/6] 停止并移除容器（docker compose down；数据卷 mysql-data / app-upload 保留）"
docker compose down
Assert-Exit "docker compose down"
if ($StopOnly) {
    Write-Host "已停止（-StopOnly），未启动。" -ForegroundColor Yellow
    exit 0
}

# ---------------------------------------------------------------- [3/6] 产物
if ($SkipBuild) {
    Write-Step "[3/6] 跳过产物构建（-SkipBuild），复用现有 dist / jar"
} else {
    Write-Step "[3/6] 重新构建前端 dist + 后端 jar（build.ps1，约 1-2 分钟）"
    $buildScript = Join-Path $ROOT "build.ps1"
    if (-not (Test-Path $buildScript)) {
        Write-Host "未找到 $buildScript，无法构建产物" -ForegroundColor Red
        exit 1
    }
    # 用子进程隔离：build.ps1 内部设了 $ErrorActionPreference=Stop，
    # 且 pnpm/vite 的 stderr 在 PS5.1 下会变成 NativeCommandError，dot-source 会污染本脚本
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript
    Assert-Exit "build.ps1 构建失败"
}

# ---------------------------------------------------------------- [4/6] 校验产物
Write-Step "[4/6] 校验宿主机产物是否完整"
$distIndex = Join-Path $ROOT "frontend\apps\web-naive\dist\index.html"
$jarPath = Join-Path $ROOT "target\Codify-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $distIndex)) {
    Write-Host "缺少 $distIndex —— 前端产物不完整，已中止（避免发布空白页）" -ForegroundColor Red
    exit 1
}
if (-not (Test-Path $jarPath)) {
    Write-Host "缺少 $jarPath —— 后端 jar 不存在，已中止" -ForegroundColor Red
    exit 1
}
Write-Host "    dist/index.html OK；jar OK"

# ---------------------------------------------------------------- [5/6] 重建镜像
Write-Step "[5/6] 重建 app / nginx / sandbox-manager 镜像（关键：不重建就还是旧页面）"
if ($NoCache) {
    docker compose build --no-cache app nginx sandbox-manager
} else {
    docker compose build app nginx sandbox-manager
}
Assert-Exit "docker compose build"

# ---------------------------------------------------------------- [6/6] 启动
Write-Step "[6/6] 启动全部服务"
docker compose up -d
Assert-Exit "docker compose up -d"
docker compose ps

# ---------------------------------------------------------------- 一致性校验
Write-Step "校验：容器内 index.html 是否与宿主机新产物一致"
$localHash = (Get-FileHash -Path $distIndex -Algorithm MD5).Hash.ToLowerInvariant()
$remoteLine = ""
for ($i = 1; $i -le 10; $i++) {
    $remoteLine = (docker exec codify-nginx md5sum /usr/share/nginx/html/index.html 2>$null | Select-Object -First 1)
    if ($LASTEXITCODE -eq 0 -and $remoteLine) { break }
    Start-Sleep -Seconds 2
}
if ($remoteLine) {
    $remoteHash = (($remoteLine -split "\s+")[0]).ToLowerInvariant()
    if ($remoteHash -eq $localHash) {
        Write-Host "    前端已生效：容器内 index.html 与宿主机一致 ($localHash)" -ForegroundColor Green
    } else {
        Write-Host "    警告：容器内 ($remoteHash) != 宿主机 ($localHash)，镜像可能用了缓存；请用 -NoCache 重试" -ForegroundColor Yellow
    }
} else {
    Write-Host "    暂无法读取容器内 index.html（nginx 可能还没起来），请执行 docker compose ps 查看状态" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "完成。访问 http://localhost ，浏览器按 Ctrl+F5 强制刷新。" -ForegroundColor Green
Write-Host "常用：.\restart.ps1              全量重建并重启"
Write-Host "      .\restart.ps1 -SkipBuild   已跑过 build.ps1，只重建镜像并重启（快）"
Write-Host "      .\restart.ps1 -NoCache     镜像缓存可疑时强制无缓存重建"
Write-Host "      .\restart.ps1 -StopOnly    仅停止"
