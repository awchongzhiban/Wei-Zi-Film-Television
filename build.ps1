#Requires -Version 5.1
<#
.SYNOPSIS
    微籽影视 — 后端一键全量构建脚本

.DESCRIPTION
    为什么需要这个脚本：
    曾经出现过"只打包 stater 模块"导致 fat jar 里嵌套的是本地仓库的旧模块 jar，
    新增的 Controller / Mapper SQL 没有进去，运行时报 Invalid bound statement，
    表现为"重启后自动恢复转码失效"等诡异问题，且难以定位。

    本脚本强制走【全量 clean install】，保证所有模块产物都是最新的，
    从而彻底消除"旧 jar 混入"这一类问题。

.PARAMETER Maven
    mvn 可执行文件路径。

.PARAMETER NoStop
    加上此开关则不停后端（若后端正在运行，Windows 会因文件占用导致 clean 失败）。

.EXAMPLE
    .\build.ps1
    .\build.ps1 -Maven "D:\tools\maven\bin\mvn.cmd"
#>
param(
    [string]$Maven = "E:\apache-maven-3.8.8\bin\mvn.cmd",
    [switch]$NoStop
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$root = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $root

function Write-Step($msg) {
    Write-Host ""
    Write-Host "=== $msg ===" -ForegroundColor Cyan
}

# ---------------------------------------------------------------- 1. 停后端
Write-Step "[1/3] 停止占用 9090 端口的后端进程（释放 jar 文件锁，否则 clean 会失败）"
if ($NoStop) {
    Write-Host "  已指定 -NoStop，跳过停止步骤" -ForegroundColor Yellow
} else {
    $stopped = $false
    $conns = Get-NetTCPConnection -LocalPort 9090 -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
        if ($proc) {
            Write-Host "  停止进程 PID=$($proc.Id) ($($proc.ProcessName))"
            Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
            $stopped = $true
        }
    }
    if (-not $stopped) {
        Write-Host "  9090 端口无监听进程，无需停止"
    } else {
        Start-Sleep -Seconds 3
    }
}

# ---------------------------------------------------------------- 2. 全量构建
Write-Step "[2/3] Maven 全量构建（clean install，覆盖全部 5 个模块 + stater 可执行 jar）"
if (-not (Test-Path $Maven)) {
    Write-Host "  未找到 mvn：$Maven" -ForegroundColor Red
    Write-Host "  请用 -Maven 参数指定正确路径，例如：.\build.ps1 -Maven 'D:\maven\bin\mvn.cmd'" -ForegroundColor Red
    exit 1
}

& $Maven clean install -o -DskipTests
if ($LASTEXITCODE -ne 0) {
    Write-Host ""
    Write-Host "构建失败（exit=$LASTEXITCODE）。请向上滚动查看 [ERROR] 行。" -ForegroundColor Red
    exit $LASTEXITCODE
}

# ---------------------------------------------------------------- 3. 产物校验
Write-Step "[3/3] 校验构建产物"
$jar = Join-Path $root "weizi_film_television_stater\target\weizi-film-television.jar"
if (Test-Path $jar) {
    $f = Get-Item $jar
    $sizeMb = [math]::Round($f.Length / 1MB, 1)
    Write-Host "  产物：$($f.Name)" -ForegroundColor Green
    Write-Host "  大小：$sizeMb MB"
    Write-Host "  时间：$($f.LastWriteTime)"
} else {
    Write-Host "  未找到产物 jar：$jar" -ForegroundColor Red
    exit 1
}

Write-Host ""
Write-Host "构建完成。" -ForegroundColor Green
Write-Host "启动后端： java -jar `"$jar`"" -ForegroundColor Green
