# ShellForge 本地一键构建脚本（前端 + 后端 jar，前后端分离部署）
# 适用：Windows PowerShell（推荐 Windows + Docker Desktop 用户使用 Windows Terminal / PowerShell）
#
# 运行前提（请提前装好）：
#   - JDK 26（须与 Dockerfile 的 JAVA_VERSION 保持一致，否则运行时报 UnsupportedClassVersionError）
#   - Node 22 + corepack / pnpm
#   - Maven Wrapper（仓库自带 ./mvnw，无需单独安装 Maven）
#   - 如需容器运行：Docker Desktop
#
# 用法（在仓库根目录执行）：
#   .\build.ps1
# 完成后执行：docker compose up -d --build
#
# 前后端分离说明：jar 不再内嵌前端静态资源（历史 static 会虚胖 jar 44MB）；
# 前端 dist 由 nginx 容器（Dockerfile.nginx）提供，外部统一走 http://localhost（nginx:80）。

$ErrorActionPreference = "Stop"

# 解析脚本所在目录（仓库根目录）
$ROOT = $PSScriptRoot
if (-not $ROOT) { $ROOT = (Get-Location).Path }
Set-Location $ROOT

Write-Host "==> [1/2] 构建前端 (web-naive) ..."
Set-Location frontend
corepack enable
# PS5.1 坑（与下方 mvnw 同源）：本脚本 $ErrorActionPreference=Stop，
# pnpm / vite 会把警告写到 stderr；当调用链输出被重定向（如 build.ps1 *> log）时，
# stderr 被包成 ErrorRecord，首条警告即抛异常中断脚本 → 后续 Maven 打包不会执行。
# 用 cmd 层合并 2>&1，PowerShell 只见纯文本流，退出码为真实值。
& cmd /c "pnpm install 2>&1"
if ($LASTEXITCODE -ne 0) { Write-Error "pnpm install 失败"; exit 1 }
Set-Location apps\web-naive

# 先把旧 dist 移出项目树（而不是原地删除）：
# 沙箱/安全软件可能拦截批量删除，若只改名不删除，旧 chunk 会残留。
$distDir = "dist"
if (Test-Path $distDir) {
    $staleDist = Join-Path $env:TEMP ("shellforge-dist-stale-" + (Get-Date -Format "yyyyMMdd-HHmmss"))
    Move-Item -Force $distDir $staleDist
    Write-Host "    旧 dist 已移至 $staleDist（可手动清理）"
}
# 同上：vite 会输出 [PLUGIN_TIMINGS] / chunk 体积警告到 stderr，裸调用会被中断
& cmd /c "npx vite build 2>&1"
if ($LASTEXITCODE -ne 0) { Write-Error "vite build 失败"; exit 1 }
if (-not (Test-Path (Join-Path $distDir "index.html"))) { Write-Error "vite build 后未找到 dist/index.html，产物异常"; exit 1 }
Set-Location $ROOT

Write-Host "==> [2/2] 清理历史遗留 static 并 Maven 打包 ..."

# 前置校验：resources 下若残留历史构建的陈旧目录，会被打进 jar（resources 插件只覆盖不删除）
$resourcesDir = [System.IO.Path]::Combine("src", "main", "resources")
$staleDirs = Get-ChildItem -Path $resourcesDir -Directory | Where-Object { $_.Name -match "static__|__stale_|dist__|__prev_" }
if ($staleDirs) {
    Write-Error ("检测到 resources 下残留陈旧目录，先清理后再构建：`n" + ($staleDirs.FullName -join "`n"))
    exit 1
}

# 前后端分离：jar 不再需要前端。若存在历史遗留的 resources/static 目录，
# 用「移出项目树」代替「原地删除」（规避批量删除被拦截导致的残留），
# 否则该目录会被 maven 继续打进 jar 虚胖 44MB。
$staticDir = [System.IO.Path]::Combine("src", "main", "resources", "static")
if (Test-Path $staticDir) {
    $legacyStatic = Join-Path $env:TEMP ("shellforge-static-legacy-" + (Get-Date -Format "yyyyMMdd-HHmmss"))
    Move-Item -Force $staticDir $legacyStatic
    Write-Host "    历史遗留 static 已移至 $legacyStatic（jar 不再内嵌前端，可手动清理）"
}

# clean 会删掉 target/upload（用户上传的图片在容器内映射于此），先备份再打包，完成后还原
$uploadDir = [System.IO.Path]::Combine("target", "upload")
$uploadBackup = $null
if (Test-Path $uploadDir) {
    $uploadBackup = Join-Path $env:TEMP ("shellforge-upload-bak-" + (Get-Date -Format "yyyyMMdd-HHmmss"))
    Copy-Item -Recurse -Force $uploadDir $uploadBackup
    Write-Host "    已备份 target/upload -> $uploadBackup"
}

# PS5.1 坑：本脚本 $ErrorActionPreference=Stop，若 mvnw 的 stderr（lombok 警告）
# 在调用链输出被重定向（如 push-acr.ps1 的 *>&1）时会被包装成 ErrorRecord，
# 首条警告即抛异常杀掉 mvnw，$LASTEXITCODE 非 0 误判打包失败。
# 用 cmd /c 在 cmd 层合并 2>&1，PowerShell 只见纯文本流，退出码为 Maven 真实值。
& cmd /c ".\mvnw.cmd -B clean package -DskipTests 2>&1"
if ($LASTEXITCODE -ne 0) {
    if ($uploadBackup) { Write-Host "    打包失败，upload 备份保留在 $uploadBackup" }
    Write-Error "mvnw package 失败"; exit 1
}

# 还原上传目录
if ($uploadBackup) {
    New-Item -ItemType Directory -Force -Path $uploadDir | Out-Null
    Copy-Item -Recurse -Force (Join-Path $uploadBackup "*") $uploadDir
    Write-Host "    target/upload 已从 $uploadBackup 还原"
}

# jar 轻量复核：jar 必须存在，且 BOOT-INF/classes/static 条目数必须为 0
# （>0 说明历史遗留 static 未清干净，前端仍被打进 jar）
$jarPath = Join-Path $ROOT "target\ShellForge-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $jarPath)) {
    Write-Error "未找到 $jarPath，打包产物异常"
    exit 1
}
Add-Type -AssemblyName System.IO.Compression.FileSystem | Out-Null
$zip = [System.IO.Compression.ZipFile]::OpenRead($jarPath)
try {
    $staticEntries = @($zip.Entries | Where-Object { $_.FullName -like "BOOT-INF/classes/static/*" })
} finally { $zip.Dispose() }
if ($staticEntries.Count -gt 0) {
    Write-Error ("jar 内残留 BOOT-INF/classes/static 条目 " + $staticEntries.Count + " 个，历史前端未清干净，请勿使用该 jar：`n" + (($staticEntries | Select-Object -First 5).FullName -join "`n"))
    exit 1
}
Write-Host "    jar 复核通过：BOOT-INF/classes/static 条目数为 0（前后端分离，无内嵌前端）"

Write-Host "完成：target/ShellForge-0.0.1-SNAPSHOT.jar 已生成，可执行 docker compose up -d --build"
Write-Host "（前端由 nginx 容器提供，访问 http://localhost）"
