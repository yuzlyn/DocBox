<#
.SYNOPSIS
    在 VSCode 集成终端内实时轮询并高亮显示 DocBox 数据库各核心表项变动。
#>
param(
    [string]$User = "root",
    [string]$Password = "",
    [string]$Database = "docbox",
    [int]$IntervalMs = 1500
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)

# 查找 mysql 客户端
$mysqlCmd = Get-Command mysql -ErrorAction SilentlyContinue
if ($mysqlCmd) {
    $mysqlExe = $mysqlCmd.Source
} elseif (Test-Path "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe") {
    $mysqlExe = "D:\ProgramCode\portable\mysql-8.0.28\bin\mysql.exe"
} else {
    throw "未找到 mysql.exe，请检查 MySQL 安装路径。"
}

# 解析密码：参数 > 环境变量 > config.properties > 本机默认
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

$startMysql = Join-Path $PSScriptRoot "start-mysql.ps1"
if (Test-Path $startMysql) { & $startMysql | Out-Null }

$env:MYSQL_PWD = $Password

$countSql = @"
SELECT 'notes' AS tbl, COUNT(*) AS cnt FROM notes
UNION ALL SELECT 'note_drafts', COUNT(*) FROM note_drafts
UNION ALL SELECT 'book_folders', COUNT(*) FROM book_folders
UNION ALL SELECT 'books', COUNT(*) FROM books
UNION ALL SELECT 'book_ignored', COUNT(*) FROM book_ignored
UNION ALL SELECT 'reading_progress', COUNT(*) FROM reading_progress
UNION ALL SELECT 'stats_rows', COUNT(*) FROM stats_rows
UNION ALL SELECT 'app_settings', COUNT(*) FROM app_settings
UNION ALL SELECT 'profile', COUNT(*) FROM profile
UNION ALL SELECT 'dictionary_packs', COUNT(*) FROM dictionary_packs
UNION ALL SELECT 'fonts', COUNT(*) FROM fonts
UNION ALL SELECT 'note_backgrounds', COUNT(*) FROM note_backgrounds
UNION ALL SELECT 'db_audit_log', COUNT(*) FROM db_audit_log;
"@

$detailSql = @"
SELECT '=== [1] 最近笔记 notes (Top 5) ===' AS section;
SELECT id, LEFT(title, 24) AS title, notebook_tag AS tag, CHAR_LENGTH(content) AS chars,
       FROM_UNIXTIME(last_modified/1000, '%m-%d %H:%i:%s') AS modified
FROM notes ORDER BY last_modified DESC LIMIT 5;

SELECT '=== [2] 未落盘草稿 note_drafts ===' AS section;
SELECT note_id, LEFT(title, 24) AS title, CHAR_LENGTH(content) AS chars,
       FROM_UNIXTIME(updated_at/1000, '%m-%d %H:%i:%s') AS updated
FROM note_drafts ORDER BY updated_at DESC LIMIT 5;

SELECT '=== [3] 书架与阅读进度 books / reading_progress ===' AS section;
SELECT id, LEFT(display_name, 26) AS book, COALESCE(folder_id, '(手动导入)') AS folder_id
FROM books ORDER BY GREATEST(added_at, last_opened_at) DESC LIMIT 4;
SELECT book_key, chapter, ROUND(fraction, 3) AS frac,
       FROM_UNIXTIME(updated_at/1000, '%m-%d %H:%i:%s') AS updated
FROM reading_progress ORDER BY updated_at DESC LIMIT 4;

SELECT '=== [4] 今日统计 stats_rows & 设置/名片 & 审计日志 db_audit_log ===' AS section;
SELECT day, kind, LEFT(name, 20) AS target, value
FROM stats_rows ORDER BY day DESC, value DESC LIMIT 5;
SELECT language, dark_mode, note_layout, note_sort, reader_text_scale, caret_shape, pdf_mode, cover_style FROM app_settings WHERE id = 1;
SELECT nickname, email, github FROM profile WHERE id = 1;
SELECT id, table_name, action_type, record_key, LEFT(detail, 42) AS detail
FROM db_audit_log ORDER BY id DESC LIMIT 4;
"@

$prevCounts = @{}
$prevDigest = ""

try {
    while ($true) {
        $rawCounts = & $mysqlExe --default-character-set=utf8mb4 -N -B -u $User $Database -e $countSql 2>&1
        if ($LASTEXITCODE -ne 0) {
            Clear-Host
            Write-Host "[实时监控] 无法连接 MySQL ($Database)：$rawCounts" -ForegroundColor Red
            Start-Sleep -Milliseconds $IntervalMs
            continue
        }

        $currCounts = [ordered]@{}
        foreach ($line in $rawCounts) {
            $parts = $line -split "`t"
            if ($parts.Length -eq 2) { $currCounts[$parts[0]] = [int]$parts[1] }
        }

        $detailOut = (& $mysqlExe --default-character-set=utf8mb4 -t -u $User $Database -e $detailSql 2>&1) -join "`n"
        $digest = ($rawCounts -join "|") + "||" + $detailOut

        if ($digest -ne $prevDigest) {
            Clear-Host
            $nowStr = (Get-Date).ToString("HH:mm:ss")
            Write-Host "================ DocBox MySQL 实时表项监控 [$Database] ($nowStr) ================" -ForegroundColor Cyan
            Write-Host "按 Ctrl+C 停止 | 每 $([math]::Round($IntervalMs/1000,1))s 检测，仅数据变化时刷新 | 变动项高亮显示" -ForegroundColor DarkGray
            Write-Host ""

            $col = 0
            foreach ($key in $currCounts.Keys) {
                $val = $currCounts[$key]
                $deltaText = ""
                $color = "White"
                if ($prevCounts.ContainsKey($key)) {
                    $diff = $val - $prevCounts[$key]
                    if ($diff -gt 0) {
                        $deltaText = " (+$diff)"
                        $color = "Green"
                    } elseif ($diff -lt 0) {
                        $deltaText = " ($diff)"
                        $color = "Yellow"
                    }
                }
                $cell = ("{0,-17}: {1,3}{2,-6}" -f $key, $val, $deltaText)
                Write-Host -NoNewline $cell -ForegroundColor $color
                $col++
                if ($col % 3 -eq 0) { Write-Host "" }
            }
            if ($col % 3 -ne 0) { Write-Host "" }
            Write-Host ""
            Write-Host $detailOut

            $prevCounts = @{}
            foreach ($k in $currCounts.Keys) { $prevCounts[$k] = $currCounts[$k] }
            $prevDigest = $digest
        }

        Start-Sleep -Milliseconds $IntervalMs
    }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
