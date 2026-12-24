<#
.SYNOPSIS
    清空 DocBox MySQL 业务表数据并重置单行默认配置，便于答辩演示前快速恢复干净状态。

.DESCRIPTION
    默认仅清空数据库业务表并重置 app_settings / profile 为默认单行（保留表结构、视图、触发器、
    存储过程、自定义函数与 schema_version）。
    如需同时清理本地磁盘上的测试笔记与书库副本（防止重启后端后被 scanNotes 重新扫入数据库），
    可附加 -ClearLocalFiles 参数。

.EXAMPLE
    .\reset-db.ps1
    清空 docbox 数据库业务数据（带交互确认）。

.EXAMPLE
    .\reset-db.ps1 -Yes
    免确认清空 docbox 数据库业务数据。

.EXAMPLE
    .\reset-db.ps1 -ClearLocalFiles -Yes
    清空 docbox 数据库，并同步清理默认笔记目录与书库缓存中的测试文件。
#>
param(
    [string]$User = "root",
    [string]$Password = "",
    [string]$Database = "docbox",
    [switch]$ClearLocalFiles,
    [switch]$Yes
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)

# 1. 查找 mysql 客户端
$mysqlCmd = Get-Command mysql -ErrorAction SilentlyContinue
if ($mysqlCmd) {
    $mysqlExe = $mysqlCmd.Source
} elseif (Test-Path "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe") {
    $mysqlExe = "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe"
} else {
    throw "未找到 mysql.exe，请检查 MySQL 安装路径。"
}

# 2. 确保 MySQL 已启动
$startMysql = Join-Path $PSScriptRoot "start-mysql.ps1"
if (Test-Path $startMysql) { & $startMysql }

# 3. 解析密码：参数 > 环境变量 > config.properties > 本机默认
if ([string]::IsNullOrWhiteSpace($Password)) {
    if (-not [string]::IsNullOrWhiteSpace($env:DOCBOX_DB_PASSWORD)) {
        $Password = $env:DOCBOX_DB_PASSWORD
    } else {
        $cfg = Join-Path $env:APPDATA "DocBox\config.properties"
        if (Test-Path $cfg) {
            $line = Get-Content $cfg | Where-Object { $_ -match '^\s*db\.password\s*=' } | Select-Object -First 1
            if ($line) { $Password = ($line -split '=', 2)[1].Trim() }
        }
    }
    if ([string]::IsNullOrWhiteSpace($Password)) { $Password = "123456" }
}

$notesDir = if (-not [string]::IsNullOrWhiteSpace($env:DOCBOX_NOTES_DIR)) {
    $env:DOCBOX_NOTES_DIR
} else {
    Join-Path $env:USERPROFILE "Documents\DocBox"
}
$dataDir = if (-not [string]::IsNullOrWhiteSpace($env:DOCBOX_DATA_DIR)) {
    $env:DOCBOX_DATA_DIR
} else {
    Join-Path $env:LOCALAPPDATA "DocBox"
}
$booksDir = Join-Path $dataDir "books"

if (-not $Yes) {
    Write-Host "即将清空数据库 [$Database] 的全部业务表数据，并将 app_settings 与 profile 重置为默认值。" -ForegroundColor Yellow
    if ($ClearLocalFiles) {
        Write-Host "同时将清空本地目录中的测试文件：" -ForegroundColor Yellow
        Write-Host "  - 笔记目录：$notesDir"
        Write-Host "  - 书库目录：$booksDir"
    }
    $confirm = Read-Host "确认继续？输入 y 回车确认"
    if ($confirm -notin @("y", "Y", "yes", "YES")) {
        Write-Host "已取消。"
        exit 0
    }
}

$sqlFile = (Resolve-Path (Join-Path $PSScriptRoot "sql\reset_demo.sql")).Path
$env:MYSQL_PWD = $Password
try {
    Write-Host "[Reset-DB] 正在清空数据库 [$Database]..."
    $cmd = "`"$mysqlExe`" --default-character-set=utf8mb4 -t -u $User $Database < `"$sqlFile`""
    cmd /c $cmd
    if ($LASTEXITCODE -ne 0) {
        throw "执行 reset_demo.sql 失败（退出码 $LASTEXITCODE）。"
    }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}

if ($ClearLocalFiles) {
    if (Test-Path $notesDir) {
        Get-ChildItem -Path $notesDir -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
        Write-Host "[Reset-DB] 已清空本地笔记目录：$notesDir"
    }
    if (Test-Path $booksDir) {
        Get-ChildItem -Path $booksDir -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
        Write-Host "[Reset-DB] 已清空本地书库目录：$booksDir"
    }
} else {
    Write-Host "[Reset-DB] 提示：仅清空了 MySQL 数据库。若重启后端后本地磁盘的旧 .md 笔记被自动扫回，可加 -ClearLocalFiles 一并清理。" -ForegroundColor DarkGray
}

Write-Host "[Reset-DB] 完成，数据库已恢复干净演示状态。" -ForegroundColor Green
