#Requires -Version 5.1
<#
.SYNOPSIS
    微籽影视 App — 一键环境配置脚本

.DESCRIPTION
    做三件事：
      1. 检查 Flutter 是否安装
      2. 用官方模板生成 android/ 平台代码（不覆盖已有的 lib/ 与 pubspec.yaml）
      3. 打上"允许明文 HTTP"补丁（Android 9+ 默认禁止 http，
         不打这个补丁 App 会连不上局域网后端，且报错信息看不出原因）
      4. 安装依赖（flutter pub get）

    为什么不直接把 android/ 目录写死在项目里：
    Android 工程模板随 Flutter 版本变化（Gradle 插件、Kotlin 版本、AGP 等），
    手写的配置很容易与用户本机 Flutter 版本不兼容，导致编译失败。
    用官方 flutter create 生成最稳，再打补丁即可。

.EXAMPLE
    .\setup.ps1
#>

$ErrorActionPreference = "Continue"
chcp 65001 | Out-Null
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$root = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $root

function Write-Step($msg) {
    Write-Host ""
    Write-Host "=== $msg ===" -ForegroundColor Cyan
}

# ---------------------------------------------------------------- 1. 检查 Flutter
Write-Step "[1/4] 检查 Flutter 环境"

# 依赖（chewie / video_player / cached_network_image）要求 Flutter >= 3.44
$minFlutter = [version]'3.44.0'
# 建议的最新稳定版（截至 2026-09）
$recommended = '3.47'

# 先在 PATH 里找；找不到再扫描常见安装位置。
# 原因：环境变量是"用户级"持久化的，但已经打开的终端不会自动刷新 PATH，
# 直接判定"未安装"会误报，让脚本看起来坏了。这里主动探测并补上。
$flutter = Get-Command flutter -ErrorAction SilentlyContinue

if (-not $flutter) {
    $candidates = @(
        "E:\AndroidTool\FlutterSDK\flutter_3.47.2\flutter\bin",
        "E:\AndroidTool\FlutterSDK\flutter\bin",
        "C:\src\flutter\bin",
        "C:\flutter\bin",
        "E:\flutter\bin",
        "D:\flutter\bin"
    )
    foreach ($c in $candidates) {
        if (Test-Path (Join-Path $c "flutter.bat")) {
            Write-Host "  在 PATH 中未找到，但探测到：$c" -ForegroundColor Yellow
            Write-Host "  已临时加入当前会话（持久环境变量已配置，新开终端即可生效）" -ForegroundColor Yellow
            $env:Path = $env:Path + ";" + $c
            $flutter = Get-Command flutter -ErrorAction SilentlyContinue
            break
        }
    }
}

if (-not $flutter) {
    Write-Host "  未检测到 Flutter。" -ForegroundColor Red
    Write-Host ""
    Write-Host "  请先安装 Flutter SDK（详见 README.md 的『安装 Flutter』章节）：" -ForegroundColor Yellow
    Write-Host "    https://docs.flutter.dev/get-started/install/windows" -ForegroundColor White
    Write-Host ""
    Write-Host "  建议安装最新稳定版：$recommended（最低要求 3.44）" -ForegroundColor Yellow
    Write-Host "  安装完成后重新运行本脚本。" -ForegroundColor Yellow
    exit 1
}

# 顺带补上 Android SDK 环境变量（若当前会话缺失）
if (-not $env:ANDROID_HOME) {
    foreach ($s in @("E:\AndroidTool\SDK", "$env:LOCALAPPDATA\Android\Sdk", "C:\Android\Sdk")) {
        if ($s -and (Test-Path $s)) {
            $env:ANDROID_HOME = $s
            $env:ANDROID_SDK_ROOT = $s
            Write-Host "  已补设 ANDROID_HOME = $s" -ForegroundColor Yellow
            break
        }
    }
}

# 解析 flutter --version 输出，取版本号（形如 Flutter 3.47.0 · channel stable ...）
$versionLine = (& flutter --version 2>&1) | Select-Object -First 1
Write-Host "  检测到：$versionLine" -ForegroundColor Gray

$ver = $null
if ($versionLine -match '(\d+)\.(\d+)\.(\d+)') {
    $ver = [version]"$($Matches[1]).$($Matches[2]).$($Matches[3])"
}

if ($null -eq $ver) {
    Write-Host "  无法解析 Flutter 版本，跳过版本检查（建议手动确认 >= 3.44）" -ForegroundColor Yellow
} elseif ($ver -lt $minFlutter) {
    Write-Host ""
    Write-Host "  当前 Flutter $ver 过低，依赖要求 >= $minFlutter" -ForegroundColor Red
    Write-Host ""
    Write-Host "  请升级到最新稳定版（推荐 $recommended）：" -ForegroundColor Yellow
    Write-Host "    flutter upgrade" -ForegroundColor White
    Write-Host ""
    Write-Host "  或重新下载安装：https://docs.flutter.dev/get-started/install/windows" -ForegroundColor White
    exit 1
} else {
    Write-Host "  版本检查通过（要求 >= $minFlutter，建议 $recommended）" -ForegroundColor Green
}

# ---------------------------------------------------------------- 2. 生成平台代码
Write-Step "[2/4] 生成平台代码（android）"
if (Test-Path (Join-Path $root "android")) {
    Write-Host "  android/ 已存在，跳过生成（如需重新生成请手动删除该目录后重跑）" -ForegroundColor Green
} else {
    Write-Host "  正在生成（首次约需 1 分钟）..."
    # 只生成 android，避免本机没装 Xcode 时报错
    & flutter create --platforms=android .
    if ($LASTEXITCODE -ne 0) {
        Write-Host "  生成失败，请查看上方错误。" -ForegroundColor Red
        exit $LASTEXITCODE
    }
    Write-Host "  平台代码已生成" -ForegroundColor Green
}

# ---------------------------------------------------------------- 3. HTTP 明文补丁
Write-Step "[3/4] 配置允许明文 HTTP（关键）"

$xmlDir = Join-Path $root "android/app/src/main/res/xml"
$xmlFile = Join-Path $xmlDir "network_security_config.xml"

if (-not (Test-Path $xmlDir)) {
    New-Item -ItemType Directory -Path $xmlDir -Force | Out-Null
}

$template = Join-Path $root "android_network_security_config.xml"
if (Test-Path $template) {
    Copy-Item $template $xmlFile -Force
    Write-Host "  已写入 network_security_config.xml" -ForegroundColor Green
} else {
    Write-Host "  未找到模板 android_network_security_config.xml，跳过" -ForegroundColor Yellow
}

# 修改 AndroidManifest.xml：补上 networkSecurityConfig 与 usesCleartextTraffic
$manifest = Join-Path $root "android/app/src/main/AndroidManifest.xml"
if (Test-Path $manifest) {
    $content = Get-Content $manifest -Raw -Encoding UTF8
    $changed = $false

    if ($content -notmatch 'networkSecurityConfig') {
        $content = $content -replace '<application(\s)', '<application android:networkSecurityConfig="@xml/network_security_config" android:usesCleartextTraffic="true"$1'
        $changed = $true
        Write-Host "  已在 <application> 上补充 networkSecurityConfig 与 usesCleartextTraffic" -ForegroundColor Green
    } else {
        Write-Host "  AndroidManifest.xml 已包含相关配置，跳过" -ForegroundColor Green
    }

    if ($changed) {
        Set-Content -Path $manifest -Value $content -Encoding UTF8 -NoNewline
    }
} else {
    Write-Host "  未找到 AndroidManifest.xml，请手动配置明文 HTTP" -ForegroundColor Yellow
}

# ---------------------------------------------------------------- 4. 安装依赖
Write-Step "[4/4] 安装依赖（flutter pub get）"
& flutter pub get
if ($LASTEXITCODE -ne 0) {
    Write-Host "  依赖安装失败，请查看上方错误。" -ForegroundColor Red
    exit $LASTEXITCODE
}

Write-Host ""
Write-Host "配置完成！" -ForegroundColor Green
Write-Host ""
Write-Host "接下来：" -ForegroundColor White
Write-Host "  1. 手机开启开发者选项 + USB 调试，用数据线连电脑" -ForegroundColor White
Write-Host "  2. 确认手机与服务器在同一 WiFi 下" -ForegroundColor White
Write-Host "  3. 运行： flutter run" -ForegroundColor White
Write-Host ""
Write-Host "  如需修改服务器地址：App 内『我的 → 服务器设置』" -ForegroundColor White
