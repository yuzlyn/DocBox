<#
.SYNOPSIS
    构建 DocBox 桌面前端，并可选等待后端 HTTP 服务（127.0.0.1:8765/api/health）就绪。
#>
param(
    [switch]$WaitForBackend,
    [int]$WaitSeconds = 30
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

$nodeDir = "D:\ProgramCode\portable\node-v24.24.0-win-x64"
if (Test-Path $nodeDir) {
    $env:PATH = "$nodeDir;$env:PATH"
}

$frontendDir = (Resolve-Path (Join-Path $PSScriptRoot "..\..\desktop-frontend")).Path

Push-Location $frontendDir
try {
    # Node 24 / npm 11 默认限制 install scripts，若 npm ci 后缺少 electron.exe 则自动补全
    $electronExe = Join-Path $frontendDir "node_modules\electron\dist\electron.exe"
    $electronInstaller = Join-Path $frontendDir "node_modules\electron\install.js"
    if (-not (Test-Path $electronExe) -and (Test-Path $electronInstaller)) {
        Write-Host "[DocBox-Frontend] 检测到缺少 Electron 二进制，正在从缓存补全..."
        & node.exe $electronInstaller
        if ($LASTEXITCODE -ne 0) {
            throw "Electron 二进制补全失败（退出码 $LASTEXITCODE）。"
        }
    }

    $distIndex = Join-Path $frontendDir "dist\index.html"
    $needsBuild = -not (Test-Path $distIndex)
    if (-not $needsBuild) {
        $distTime = (Get-Item $distIndex).LastWriteTime
        $newerSrc = Get-ChildItem (Join-Path $frontendDir "src") -Recurse -File |
            Where-Object { $_.LastWriteTime -gt $distTime } | Select-Object -First 1
        if ($newerSrc) { $needsBuild = $true }
    }

    if ($needsBuild) {
        Write-Host "[DocBox-Frontend] 检测到源码更新或缺少产物，正在执行 npm.cmd run build..."
        & npm.cmd run build
        if ($LASTEXITCODE -ne 0) {
            throw "前端构建失败（退出码 $LASTEXITCODE）。"
        }
    } else {
        Write-Host "[DocBox-Frontend] dist/index.html 已是最新，跳过重复构建。"
    }
} finally {
    Pop-Location
}

if ($WaitForBackend) {
    Write-Host "[DocBox-Frontend] 正在等待后端健康检查 http://127.0.0.1:8765/api/health ..."
    $deadline = (Get-Date).AddSeconds($WaitSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-RestMethod -Uri "http://127.0.0.1:8765/api/health" -TimeoutSec 2
            if ($resp.ok) {
                Write-Host "[DocBox-Frontend] 后端已就绪（MySQL 已连接），即将打开桌面应用。"
                exit 0
            }
        } catch {
            # 后端尚在启动或处于断点暂停，继续轮询
        }
        Start-Sleep -Milliseconds 500
    }
    Write-Host "[DocBox-Frontend] 提示：等待后端超时，前端将以离线示例模式启动，后端就绪后点左下角重新连接即可。"
}
