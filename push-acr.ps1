<#
.SYNOPSIS
    把本地 Codify 三个容器提交为镜像，推送到阿里云 ACR 公开仓库。

.DESCRIPTION
    仓库：registry.cn-hangzhou.aliyuncs.com/hbcit_linux/
    镜像：codify-app / codify-nginx / codify-mysql
    历史 v1.0 推送记录见 .workbuddy/memory/2026-09-15.md。

    重要：dist / jar 是 COPY 进镜像的，不是挂载卷。若上次只跑了
    docker compose up -d（无 --build），容器仍是旧镜像，直接 commit 会把旧代码推上去。
    因此本脚本默认先重建产物与镜像并重启容器，再做 commit + push。

    凭据已存于 Docker Desktop credential store（AllanFeng），通常无需 docker login。

    注意：docker commit 不捕获命名卷 mysql-data / app-upload，
    业务数据迁移需另用 deploy/SQL/2data.sql（mysqldump）。

.PARAMETER Tag
    镜像标签，默认 v1.0（与 deploy/docker-compose.yml 一致，推送即生效）。
    如需保留旧版本，用 -Tag v1.1 并同步修改 deploy/docker-compose.yml 的三个 image。

.PARAMETER SkipRebuild
    跳过 build.ps1 与 compose up -d --build，直接提交当前运行中的容器。
    仅在确认容器已是最新镜像时使用。

.PARAMETER ExcludeMysql
    不推送 mysql 镜像（约 1.1GB，内容基本不变时省时）。

.EXAMPLE
    .\push-acr.ps1
    .\push-acr.ps1 -SkipRebuild
    .\push-acr.ps1 -Tag v1.1 -ExcludeMysql
#>
[CmdletBinding()]
param(
    [string]$Tag = "v1.0",
    [switch]$SkipRebuild,
    [switch]$ExcludeMysql
)

# 不能用 Stop：PowerShell 5.1 会把 native 命令的 stderr 包装成 NativeCommandError
$ErrorActionPreference = "Continue"

$ROOT = $PSScriptRoot
if (-not $ROOT) { $ROOT = (Get-Location).Path }
Set-Location $ROOT

# Docker 凭据按 registry 主机名存储（不含命名空间），docker login 也用主机名
# 默认双站推送：杭州（历史默认）+ 上海（2026-12-01 新增）。
# 可用环境变量 CODIFY_ACR_REGISTRY 覆盖为单一 registry（填完整 namespace）。
$envReg = $env:CODIFY_ACR_REGISTRY
if ($envReg) {
    $REGS = @($envReg)
} else {
    $REGS = @(
        "registry.cn-hangzhou.aliyuncs.com/hbcit_linux",
        "registry.cn-shanghai.aliyuncs.com/hbcit_linux"
    )
}
$REG_HOSTS = @($REGS | ForEach-Object { ($_ -split '/')[0] } | Select-Object -Unique)
$CONTAINERS = @(
    @{ Name = "codify-app";   Repo = "codify-app" },
    @{ Name = "codify-nginx"; Repo = "codify-nginx" },
    @{ Name = "codify-mysql"; Repo = "codify-mysql" }
)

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

Write-Host "Codify -> 阿里云 ACR 公开仓库 | tag=$Tag | registries=$($REGS -join ', ')" -ForegroundColor Green

# ---------------------------------------------------------------- [1/5]
Write-Step "[1/5] 检查 Docker daemon"
docker info 1>$null
Assert-Exit "Docker 未就绪，请先启动 Docker Desktop，等鲸鱼图标稳定后重试"

# ---------------------------------------------------------------- [2/5]
Write-Step "[2/5] 检查 ACR 登录凭据"
$helper = Get-Command docker-credential-desktop.exe -ErrorAction SilentlyContinue
if ($helper) {
    $cred = (& $helper.Source list 2>$null | Out-String)
    foreach ($rh in $REG_HOSTS) {
        if ($cred -match [regex]::Escape($rh)) {
            Write-Host "    凭据已就绪：$rh（Docker Desktop credential store）"
        } else {
            Write-Host "    警告：凭据列表中没有 $rh，push 可能失败；请先执行" -ForegroundColor Yellow
            Write-Host "        docker login --username=AllanFeng $rh" -ForegroundColor Yellow
        }
    }
} else {
    Write-Host "    未找到 credential helper，跳过检查（push 若报 unauthorized 请手动 docker login）" -ForegroundColor Yellow
}

# ---------------------------------------------------------------- [3/5]
Write-Step "[3/5] 重建产物与容器（保证推上去的是最新代码）"
if ($SkipRebuild) {
    Write-Host "    跳过重建（-SkipRebuild），直接提交当前运行中的容器" -ForegroundColor Yellow
} else {
    $buildScript = Join-Path $ROOT "build.ps1"
    if (-not (Test-Path $buildScript)) {
        Write-Host "未找到 $buildScript" -ForegroundColor Red
        exit 1
    }
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript
    Assert-Exit "build.ps1 构建失败"
    # --build 是关键：不重建镜像，容器仍用旧的 dist / jar
    docker compose up -d --build
    Assert-Exit "docker compose up -d --build"
}

# ---------------------------------------------------------------- [4/5]
Write-Step "[4/5] 校验三个容器都在运行"
foreach ($c in $CONTAINERS) {
    if ($ExcludeMysql -and $c.Name -eq "codify-mysql") { continue }
    $name = $c.Name
    # 关键：不要用 Select-Object -First 1 截断 native 命令输出。
    # PowerShell 会提前关闭管道使 docker 进程异常退出，$LASTEXITCODE 变成 -1，
    # 于是「明明返回 true」也被判为未运行（2026-11-08 实证）。
    # 这里只依据输出值判断，不依赖 $LASTEXITCODE。
    $state = docker inspect --format '{{.State.Running}}' $name 2>$null
    if ($state -ne "true") {
        Write-Host "容器 $name 不存在或未运行，请先执行 docker compose up -d --build" -ForegroundColor Red
        exit 1
    }
    Write-Host "    $name OK (running)"
}

# ---------------------------------------------------------------- [5/5]
Write-Step "[5/5] docker commit + docker push（双站）"
foreach ($c in $CONTAINERS) {
    if ($ExcludeMysql -and $c.Name -eq "codify-mysql") { continue }
    $name = $c.Name
    # 先 commit 到本地 tag，再分别推到各站，避免重复 commit
    $localTarget = "$($c.Repo):$Tag"
    docker commit $name $localTarget
    Assert-Exit "docker commit $name"
    foreach ($reg in $REGS) {
        $target = "$reg/$($c.Repo):$Tag"
        docker tag $localTarget $target
        Assert-Exit "docker tag $localTarget $target"
        Write-Host "---- $name -> $target"
        # --platform linux/amd64 排除 OCI attestation，兼容 ACR 老网关
        docker push --platform linux/amd64 $target
        if ($LASTEXITCODE -ne 0) {
            Write-Host "警告：推送失败 $target（可能是该站未登录），继续其它站" -ForegroundColor Yellow
        }
    }
}

Write-Host ""
Write-Host "完成。镜像已推送到 $($REGS -join ', ')（tag=$Tag）。" -ForegroundColor Green
Write-Host "目标服务器更新（同名 tag 被覆盖，必须显式 pull）：" -ForegroundColor Green
Write-Host "    cd deploy && docker compose pull && docker compose up -d"
Write-Host "提示：docker commit 不含 mysql-data / app-upload 卷数据；业务数据迁移用 deploy/SQL/2data.sql。"
