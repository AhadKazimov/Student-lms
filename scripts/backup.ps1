<#
.SYNOPSIS
  Backs up the LMS database to a dated .sql file and keeps the newest copies.
.DESCRIPTION
  Uses mysqldump --single-transaction: a consistent copy while the app keeps running.
  The dump has no USE or CREATE DATABASE line, so it can only be loaded into a database you name
  (restore-check.ps1 loads it into a scratch database, never into lms_db).
  Settings come from the same properties files as the app; the password goes through a temporary
  option file that is deleted afterwards.
.EXAMPLE
  powershell -File scripts\backup.ps1
  powershell -File scripts\backup.ps1 -Dir D:\lms-backups -Keep 30
#>
param(
    [string]$Dir = (Join-Path $PSScriptRoot '..\backups'),
    [int]$Keep = 14,
    [string]$MySqlBin
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'DbSettings.ps1')

$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$db = Read-LmsDbSettings -Root $root
$dump = Find-MySqlTool -Name 'mysqldump' -BinDir $MySqlBin
New-Item -ItemType Directory -Force -Path $Dir | Out-Null
$file = Join-Path (Resolve-Path $Dir) ("{0}_{1}.sql" -f $db.Database, (Get-Date -Format 'yyyy-MM-dd_HHmmss'))
$options = New-LmsOptionFile -Db $db
try {
    # --no-tablespaces: avoids needing the PROCESS privilege. --routines/--triggers/--events: everything, not just tables.
    & $dump "--defaults-extra-file=$options" --single-transaction --routines --triggers --events --no-tablespaces `
        --set-gtid-purged=OFF --default-character-set=utf8mb4 "--result-file=$file" $db.Database
    if ($LASTEXITCODE -ne 0) { throw "mysqldump failed with exit code $LASTEXITCODE" }
} finally {
    Remove-Item $options -Force -ErrorAction SilentlyContinue
}
$size = (Get-Item $file).Length
if ($size -lt 1000) { throw "The backup is suspiciously small ($size bytes): $file" }
Write-Output ("Backup written: {0} ({1:N0} KB)" -f $file, ($size / 1KB))

$old = Get-ChildItem -Path $Dir -Filter "$($db.Database)_*.sql" | Sort-Object Name -Descending | Select-Object -Skip $Keep
foreach ($f in $old) { Remove-Item $f.FullName -Force; Write-Output "Removed old backup: $($f.Name)" }
