<#
.SYNOPSIS
    确保本机便携版 MySQL 8.0 在 127.0.0.1:3306 处于运行状态。
#>
param(
    [int]$Port = 3306,
    [string]$MysqlRoot = "D:\ProgramCode\portable\mysql-8.0.28",
    [int]$TimeoutSeconds = 15
)

$ErrorActionPreference = "Stop"

function Test-TcpPort {
    param([string]$TargetHost, [int]$TargetPort)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $async = $client.BeginConnect($TargetHost, $TargetPort, $null, $null)
        if ($async.AsyncWaitHandle.WaitOne(400, $false)) {
            $client.EndConnect($async)
            $client.Close()
            return $true
        }
        $client.Close()
        return $false
    } catch {
        return $false
    }
}

if (Test-TcpPort -TargetHost "127.0.0.1" -TargetPort $Port) {
    Write-Host "[MySQL] 127.0.0.1:$Port 已在运行。"
    exit 0
}

$mysqld = Join-Path $MysqlRoot "bin\mysqld.exe"
$myIni  = Join-Path $MysqlRoot "my.ini"

if (-not (Test-Path $mysqld)) {
    $cmd = Get-Command mysqld -ErrorAction SilentlyContinue
    if ($cmd) {
        $mysqld = $cmd.Source
    } else {
        throw "未找到 mysqld.exe（检查路径：$mysqld），请先手动启动 MySQL 8.0 服务。"
    }
}

$argsList = @()
if (Test-Path $myIni) {
    $argsList += "--defaults-file=$myIni"
}

Write-Host "[MySQL] 正在后台启动：$mysqld $($argsList -join ' ')"
Start-Process -FilePath $mysqld -ArgumentList $argsList -WindowStyle Hidden

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    if (Test-TcpPort -TargetHost "127.0.0.1" -TargetPort $Port) {
        Write-Host "[MySQL] 启动成功，已监听 127.0.0.1:$Port。"
        exit 0
    }
    Start-Sleep -Milliseconds 300
}

throw "等待 MySQL 启动超时（$TimeoutSeconds 秒），请检查 $MysqlRoot 下的错误日志。"
