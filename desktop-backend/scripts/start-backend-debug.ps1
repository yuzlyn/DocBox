<#
.SYNOPSIS
    构建并以 JDWP 远程调试模式启动 DocBox 桌面后端（供 VSCode F5 附加断点）。
#>
param(
    [switch]$Suspend,
    [int]$DebugPort = 5005,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)

Write-Host "[DocBox-Debug] Starting backend..."

$backendDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$startMysql = Join-Path $PSScriptRoot "start-mysql.ps1"

# 1. 确保 MySQL 8.0 已运行
& $startMysql

# 2. 锁定 JDK 21（匹配 build.gradle.kts 中的 jvmToolchain(21)）
$jdk21 = "C:\Users\ch\.jdks\ms-21.0.11"
if (Test-Path (Join-Path $jdk21 "bin\java.exe")) {
    $env:JAVA_HOME = $jdk21
    $javaExe = Join-Path $jdk21 "bin\java.exe"
} elseif ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    $javaExe = Join-Path $env:JAVA_HOME "bin\java.exe"
} else {
    $javaExe = (Get-Command java).Source
}

# 3. 补齐默认开发库密码（若未设置环境变量且无 %APPDATA%\DocBox\config.properties）
$configFile = Join-Path $env:APPDATA "DocBox\config.properties"
if ([string]::IsNullOrWhiteSpace($env:DOCBOX_DB_PASSWORD) -and -not (Test-Path $configFile)) {
    $env:DOCBOX_DB_PASSWORD = "123456"
    Write-Host "[DocBox-Debug] 未检测到 config.properties，已使用本机便携版 MySQL 默认密码（可通过 DOCBOX_DB_PASSWORD 覆盖）。"
}

# 4. 如端口 8765 已被旧后端占用，自动清理残留的 DocBox 后端进程，避免端口冲突
$existingConn = Get-NetTCPConnection -LocalPort 8765 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($existingConn) {
    $proc = Get-CimInstance Win32_Process -Filter "ProcessId = $($existingConn.OwningProcess)" -ErrorAction SilentlyContinue
    if ($proc -and $proc.CommandLine -match "com\.yuzlyn\.docbox\.desktop\.MainKt|docbox-desktop-backend") {
        Write-Host "[DocBox-Debug] 检测到旧的 DocBox 后端进程 (PID=$($proc.ProcessId))，正在重启..."
        Stop-Process -Id $proc.ProcessId -Force -ErrorAction SilentlyContinue
        Start-Sleep -Milliseconds 500
    } else {
        throw "端口 8765 已被其他程序占用（PID=$($existingConn.OwningProcess)），请先释放端口。"
    }
}

# 5. 增量打包安装目录，保证 .class 字节码与 .kt 源码同步
$libDir = Join-Path $backendDir "build\install\docbox-desktop-backend\lib"
if (-not $SkipBuild -or -not (Test-Path $libDir)) {
    Write-Host "[DocBox-Debug] 正在增量构建后端 (gradlew installDist)..."
    Push-Location $backendDir
    try {
        & (Join-Path $backendDir "gradlew.bat") installDist --console=plain
        if ($LASTEXITCODE -ne 0) {
            throw "gradlew installDist 构建失败（退出码 $LASTEXITCODE）。"
        }
    } finally {
        Pop-Location
    }
}

$suspendFlag = if ($Suspend) { "y" } else { "n" }
$jdwpArg = "-agentlib:jdwp=transport=dt_socket,server=y,suspend=$suspendFlag,address=127.0.0.1:$DebugPort"
$cp = "$libDir\*"

Write-Host "[DocBox-Debug] 使用 JVM: $javaExe"
Write-Host "[DocBox-Debug] JDWP 端口: 127.0.0.1:$DebugPort (suspend=$suspendFlag)"

Set-Location $backendDir
& $javaExe `
    "-Dfile.encoding=UTF-8" `
    "-Dstdout.encoding=UTF-8" `
    "-Dstderr.encoding=UTF-8" `
    $jdwpArg `
    "-cp" $cp `
    "com.yuzlyn.docbox.desktop.MainKt"
