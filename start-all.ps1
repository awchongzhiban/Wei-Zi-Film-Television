#Requires -Version 5.1
<#
.SYNOPSIS
    微籽影视 — 一键启动所有服务（家庭自用推荐入口）

.DESCRIPTION
    按顺序拉起整套环境：MySQL(MariaDB) -> Redis -> MinIO -> 后端 -> 前端，
    并等待每个服务真正可连后才启动下一个，最后自动跑一次自检。

    为什么需要它：
    MySQL 与 Redis 都是手动启动的进程，电脑重启后不会自动恢复。
    之前就出现过"网站打不开"而实际只是数据库没起来的情况——
    表现是报"系统繁忙"，但真正原因很难看出来。这个脚本把依赖顺序固定下来，
    避免家人遇到问题时无从下手。

.PARAMETER SkipFrontend
    不启动前端（只跑后端与依赖服务）。

.PARAMETER SkipSelfCheck
    启动完成后不自动运行自检。

.EXAMPLE
    .\start-all.ps1
    .\start-all.ps1 -SkipFrontend
#>
param(
    [switch]$SkipFrontend,
    [switch]$SkipSelfCheck
)

$ErrorActionPreference = "Continue"
chcp 65001 | Out-Null
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$root = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $root

# 依赖服务路径：若你的安装位置不同，改这里即可
$MysqlExe    = "E:\conmmonWare\mariadb112\bin\mysqld.exe"
$MysqlCli    = "E:\conmmonWare\mariadb112\bin\mysql.exe"
$MysqlPort   = 3307
$RedisExe    = "E:\redis\redis-server.exe"
$RedisPort   = 6379
$MinioExe    = "E:\conmmonWare\minio\bin\minio.exe"
# 注意：实际数据在 F 盘的这个目录（含 weizi-image / weizi-media 两个桶）。
# E:\conmmonWare\minio\data 是空目录，指向它会导致所有海报与视频"消失"。
$MinioData   = "F:\conmmonWare\minio\data"
$MinioPort   = 9000
$BackendJar  = Join-Path $root "weizi_film_television_stater\target\weizi-film-television.jar"
$BackendPort = 9090
$FrontendDir = Join-Path $root "weizi_film_television_user_frontend"
$FrontendPort = 5173

function Write-Step($msg) {
    Write-Host ""
    Write-Host "=== $msg ===" -ForegroundColor Cyan
}

function Test-Port($port) {
    return [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)
}

<#
    等待端口可连接。
    关键：不能只等"进程存在"，必须等端口真正 LISTEN，
    否则后端会先于数据库启动，连接池初始化失败后即便数据库后来起来了也要重启后端。
#>
function Wait-ForPort($port, $name, $timeoutSec = 45) {
    $elapsed = 0
    while ($elapsed -lt $timeoutSec) {
        if (Test-Port $port) {
            Write-Host "  $name 已就绪（端口 $port）" -ForegroundColor Green
            return $true
        }
        Start-Sleep -Seconds 2
        $elapsed += 2
    }
    Write-Host "  等待 $name 超时（${timeoutSec}s），请检查 $name 是否能正常启动" -ForegroundColor Red
    return $false
}

# ---------------------------------------------------------------- 1. MySQL
Write-Step "[1/4] MySQL / MariaDB"
if (Test-Port $MysqlPort) {
    Write-Host "  已在运行，跳过" -ForegroundColor Green
} else {
    if (-not (Test-Path $MysqlExe)) {
        Write-Host "  未找到 $MysqlExe，请修改脚本中的 `$MysqlExe 路径" -ForegroundColor Red
        exit 1
    }
    Write-Host "  启动中..."
    Start-Process -FilePath $MysqlExe -ArgumentList "--console" -WindowStyle Hidden `
        -RedirectStandardOutput "$env:TEMP\weizi_mysqld_out.log" `
        -RedirectStandardError "$env:TEMP\weizi_mysqld_err.log"
    if (-not (Wait-ForPort $MysqlPort "MySQL")) { exit 1 }
}

# ---------------------------------------------------------------- 2. Redis
Write-Step "[2/4] Redis"
if (Test-Port $RedisPort) {
    Write-Host "  已在运行，跳过" -ForegroundColor Green
} else {
    if (-not (Test-Path $RedisExe)) {
        Write-Host "  未找到 $RedisExe，请修改脚本中的 `$RedisExe 路径" -ForegroundColor Red
        exit 1
    }
    Write-Host "  启动中..."
    Start-Process -FilePath $RedisExe -WindowStyle Hidden `
        -RedirectStandardOutput "$env:TEMP\weizi_redis_out.log" `
        -RedirectStandardError "$env:TEMP\weizi_redis_err.log"
    if (-not (Wait-ForPort $RedisPort "Redis")) { exit 1 }
}

# ------------------------------------------------------- 3. MinIO（对象存储）
Write-Step "[3/5] MinIO（影片与图片存储）"
if (Test-Port $MinioPort) {
    Write-Host "  已在运行，跳过" -ForegroundColor Green
} else {
    if (-not (Test-Path $MinioExe)) {
        Write-Host "  未找到 $MinioExe，请修改脚本中的 `$MinioExe 路径" -ForegroundColor Red
        exit 1
    }
    Write-Host "  启动中..."
    # MinIO 的账号密码通过环境变量传入，必须在启动子进程前设置，且必须与后端配置一致：
    # 不同于"随便起一个 MinIO"——凭据对不上时后端会报
    # "The Access Key Id you provided does not exist"，表现为所有海报与视频都打不开。
    # 这里的值取自 weizi_film_television_support/src/main/resources/application.yml 的 minio.access-key / secret-key
    $env:MINIO_ROOT_USER = "6VvDEMqf6AAhzz35aLs8"
    $env:MINIO_ROOT_PASSWORD = "cNoNhdqdmnlC0MnMgYILcFKB8GOSE6b3KF8473F7"
    Start-Process -FilePath $MinioExe `
        -ArgumentList "server", $MinioData, "--console-address", ":9001" -WindowStyle Hidden `
        -RedirectStandardOutput "E:\conmmonWare\minio\logs\minio_out.log" `
        -RedirectStandardError "E:\conmmonWare\minio\logs\minio_err.log"
    if (-not (Wait-ForPort $MinioPort "MinIO")) {
        Write-Host "  MinIO 未就绪，海报与视频将无法访问" -ForegroundColor Red
        exit 1
    }
}

# ---------------------------------------------------------------- 4. 后端
Write-Step "[4/5] 后端服务"
if (Test-Port $BackendPort) {
    Write-Host "  后端已在运行（端口 $BackendPort），跳过启动" -ForegroundColor Green
} else {
    if (-not (Test-Path $BackendJar)) {
        Write-Host "  未找到 $BackendJar" -ForegroundColor Red
        Write-Host "  请先运行 .\build.ps1 构建后端" -ForegroundColor Yellow
        exit 1
    }
    Write-Host "  启动中（首次启动约需 30 秒）..."
    Start-Process -FilePath "java" -ArgumentList "-jar", "`"$BackendJar`"" -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $root "boot.log") `
        -RedirectStandardError (Join-Path $root "boot_err.log")
    if (-not (Wait-ForPort $BackendPort "后端" 90)) {
        Write-Host "  后端启动失败，请查看 boot_err.log" -ForegroundColor Red
        exit 1
    }
}

# ---------------------------------------------------------------- 5. 前端
Write-Step "[5/5] 前端（用户端）"
if ($SkipFrontend) {
    Write-Host "  已指定 -SkipFrontend，跳过" -ForegroundColor Yellow
} elseif (Test-Port $FrontendPort) {
    Write-Host "  前端已在运行（端口 $FrontendPort），跳过启动" -ForegroundColor Green
} else {
    Write-Host "  启动中..."
    Start-Process -FilePath "cmd" -ArgumentList "/c", "cd /d `"$FrontendDir`" && npm run dev" -WindowStyle Hidden
    Wait-ForPort $FrontendPort "前端" 40 | Out-Null
}

# ---------------------------------------------------------------- 自检
if (-not $SkipSelfCheck) {
    # 后端刚起来时组件还在初始化，给它一点时间再自检，避免误报
    Write-Host ""
    Write-Host "等待后端完成初始化..." -ForegroundColor Cyan
    Start-Sleep -Seconds 8
    & (Join-Path $root "selfcheck.ps1")
    exit $LASTEXITCODE
}

Write-Host ""
Write-Host "启动完成。" -ForegroundColor Green
Write-Host "  用户端： http://localhost:$FrontendPort" -ForegroundColor White
Write-Host "  管理端接口： http://localhost:$BackendPort" -ForegroundColor White
