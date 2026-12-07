<#
.SYNOPSIS
    初始化 DocBox 桌面版后端的 MySQL 数据库。

.DESCRIPTION
    创建数据库（默认 docbox）并执行 src/main/resources/db/schema.sql。
    可重复执行；建表语句全部是 IF NOT EXISTS。

.EXAMPLE
    .\init-db.ps1 -User root -Password 你的密码

.EXAMPLE
    .\init-db.ps1 -User docbox -Password 你的密码 -Database docbox_dev -Mysql "D:\ProgramCode\MySQL\bin\mysql.exe"
#>
param(
    [string]$User = "root",
    [Parameter(Mandatory = $true)][string]$Password,
    [string]$Database = "docbox",
    [string]$Mysql = ""
)

$ErrorActionPreference = "Continue"

if ([string]::IsNullOrWhiteSpace($Mysql)) {
    $command = Get-Command mysql -ErrorAction SilentlyContinue
    if ($command) {
        $Mysql = $command.Source
    } elseif (Test-Path "D:\ProgramCode\MySQL\bin\mysql.exe") {
        $Mysql = "D:\ProgramCode\MySQL\bin\mysql.exe"
    } else {
        throw "找不到 mysql 客户端；请用 -Mysql 指定完整路径。"
    }
}

$schema = Join-Path $PSScriptRoot "..\src\main\resources\db\schema.sql"
$schema = (Resolve-Path $schema).Path

Write-Host "使用客户端：$Mysql"
Write-Host "创建数据库：$Database"

$env:MYSQL_PWD = $Password
try {
    $create = "CREATE DATABASE IF NOT EXISTS ``$Database`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
    & $Mysql -u $User -e $create
    if ($LASTEXITCODE -ne 0) { throw "创建数据库失败（退出码 $LASTEXITCODE）" }

    Write-Host "导入结构：$schema"
    $cmd = "`"$Mysql`" -u $User $Database < `"$schema`""
    cmd /c $cmd
    if ($LASTEXITCODE -ne 0) { throw "导入结构失败（退出码 $LASTEXITCODE）" }

    Write-Host "校验："
    & $Mysql -u $User $Database -e "SHOW TABLES; SELECT * FROM schema_version;"
    Write-Host "完成。"
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
