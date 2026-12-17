<#
.SYNOPSIS
    初始化或升级 DocBox 桌面端 MySQL 数据库。

.DESCRIPTION
    按顺序执行：建库（utf8mb4） -> schema.sql -> （默认）advanced.sql
    -> （可选 -WithSeed）seed.sql -> （可选 -Verify）verify.sql。
    所有步骤均为幂等操作，可对新库或老库重复执行。

.EXAMPLE
    .\init-db.ps1 -User root -Password 你的密码

.EXAMPLE
    .\init-db.ps1 -User root -Password 你的密码 -Database docbox_demo -WithSeed -Verify
#>
param(
    [string]$User = "root",
    [Parameter(Mandatory = $true)][string]$Password,
    [string]$Database = "docbox",
    [string]$Mysql = "",
    [bool]$WithAdvanced = $true,
    [switch]$WithSeed,
    [switch]$Verify,
    [switch]$ForceSeed
)

$ErrorActionPreference = "Stop"
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)

if ($WithSeed -and $Database -eq "docbox" -and -not $ForceSeed) {
    throw "为防止污染真实业务库 docbox，-WithSeed 默认仅建议用于 docbox_demo；如确需导入 docbox，请额外附加 -ForceSeed。"
}

if ([string]::IsNullOrWhiteSpace($Mysql)) {
    $command = Get-Command mysql -ErrorAction SilentlyContinue
    if ($command) {
        $Mysql = $command.Source
    } elseif (Test-Path "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe") {
        $Mysql = "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe"
    } elseif (Test-Path "D:\ProgramCode\MySQL\bin\mysql.exe") {
        $Mysql = "D:\ProgramCode\MySQL\bin\mysql.exe"
    } else {
        throw "找不到 mysql 客户端；请用 -Mysql 指定完整路径。"
    }
}

$schemaPath   = (Resolve-Path (Join-Path $PSScriptRoot "..\src\main\resources\db\schema.sql")).Path
$advancedPath = Join-Path $PSScriptRoot "sql\advanced.sql"
$seedPath     = Join-Path $PSScriptRoot "sql\seed.sql"
$verifyPath   = Join-Path $PSScriptRoot "sql\verify.sql"

function Invoke-MysqlQuery {
    param(
        [string]$Sql,
        [string]$TargetDb = "",
        [string]$StepName = "SQL"
    )
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        if ([string]::IsNullOrWhiteSpace($TargetDb)) {
            & $Mysql --default-character-set=utf8mb4 -u $User -e $Sql
        } else {
            & $Mysql --default-character-set=utf8mb4 -u $User $TargetDb -e $Sql
        }
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPref
    }
    if ($code -ne 0) {
        throw "$StepName 执行失败（退出码 $code）"
    }
}

function Invoke-MysqlFile {
    param(
        [string]$FilePath,
        [string]$TargetDb,
        [string]$StepName
    )
    if (-not (Test-Path $FilePath)) {
        throw "缺少脚本文件：$FilePath"
    }
    $resolved = (Resolve-Path $FilePath).Path
    Write-Host "执行 [$StepName]：$resolved"
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $cmd = "`"$Mysql`" --default-character-set=utf8mb4 -u $User $TargetDb < `"$resolved`""
        cmd /c $cmd
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPref
    }
    if ($code -ne 0) {
        throw "$StepName 执行失败（退出码 $code）"
    }
}

Write-Host "使用客户端：$Mysql"
Write-Host "目标数据库：$Database"

$env:MYSQL_PWD = $Password
try {
    Write-Host "步骤 1/5：创建数据库（utf8mb4）..."
    $createSql = "CREATE DATABASE IF NOT EXISTS ``$Database`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
    Invoke-MysqlQuery -Sql $createSql -StepName "创建数据库"

    Write-Host "步骤 2/5：导入核心表结构（schema.sql）..."
    Invoke-MysqlFile -FilePath $schemaPath -TargetDb $Database -StepName "schema.sql"

    if ($WithAdvanced) {
        Write-Host "步骤 3/5：导入高级对象与索引优化（advanced.sql）..."
        Invoke-MysqlFile -FilePath $advancedPath -TargetDb $Database -StepName "advanced.sql"
    } else {
        Write-Host "步骤 3/5：已跳过 advanced.sql（-WithAdvanced:`$false）。"
    }

    if ($WithSeed) {
        Write-Host "步骤 4/5：导入演示数据（seed.sql）..."
        Invoke-MysqlFile -FilePath $seedPath -TargetDb $Database -StepName "seed.sql"
    } else {
        Write-Host "步骤 4/5：已跳过 seed.sql（未指定 -WithSeed）。"
    }

    if ($Verify) {
        Write-Host "步骤 5/5：执行实库自动校验（verify.sql）..."
        Invoke-MysqlFile -FilePath $verifyPath -TargetDb $Database -StepName "verify.sql"
    } else {
        Write-Host "步骤 5/5：已跳过 verify.sql（未指定 -Verify）。"
    }

    Write-Host ""
    Write-Host "=== 数据库对象数量摘要（$Database）==="
    $summarySql = @"
SELECT 'BASE TABLES' AS object_type, COUNT(*) AS object_count
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
UNION ALL
SELECT 'VIEWS', COUNT(*)
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_type = 'VIEW'
UNION ALL
SELECT 'TRIGGERS', COUNT(*)
FROM information_schema.triggers
WHERE trigger_schema = DATABASE()
UNION ALL
SELECT 'PROCEDURES', COUNT(*)
FROM information_schema.routines
WHERE routine_schema = DATABASE() AND routine_type = 'PROCEDURE'
UNION ALL
SELECT 'FUNCTIONS', COUNT(*)
FROM information_schema.routines
WHERE routine_schema = DATABASE() AND routine_type = 'FUNCTION';
SELECT * FROM schema_version ORDER BY version;
"@
    Invoke-MysqlQuery -Sql $summarySql -TargetDb $Database -StepName "对象数量摘要"
    Write-Host "完成。"
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
