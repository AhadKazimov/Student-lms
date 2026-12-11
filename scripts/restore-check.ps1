<#
.SYNOPSIS
  Proves a backup can be restored: loads it into a scratch database and compares row counts with the live one.
.DESCRIPTION
  Creates the scratch database lms_restore_check (it must not exist yet), loads the newest backup (or -File)
  into it, counts the rows of every table in both databases, and drops the scratch database again.
  The live database is only read. Differences are expected for tables the app changed since the backup.
  Exit code 0 = every table matches, 1 = something differs or failed.
.EXAMPLE
  powershell -File scripts\restore-check.ps1
#>
param(
    [string]$File,
    [string]$Dir = (Join-Path $PSScriptRoot '..\backups'),
    [string]$MySqlBin
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'DbSettings.ps1')

$scratch = 'lms_restore_check'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$db = Read-LmsDbSettings -Root $root
if ($db.Database -eq $scratch) { throw "The live database cannot be the scratch database." }
$mysql = Find-MySqlTool -Name 'mysql' -BinDir $MySqlBin
if (-not $File) {
    $newest = Get-ChildItem -Path $Dir -Filter "$($db.Database)_*.sql" -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $newest) { throw "No backup found in $Dir. Run backup.ps1 first." }
    $File = $newest.FullName
}
Write-Output "Checking backup: $File"
$options = New-LmsOptionFile -Db $db

function Invoke-Sql([string]$Sql, [string]$Database = '') {
    $cmdArgs = @("--defaults-extra-file=$options", '-N', '-B', '-e', $Sql)
    if ($Database) { $cmdArgs += $Database }
    $out = & $mysql @cmdArgs
    if ($LASTEXITCODE -ne 0) { throw "mysql failed: $Sql" }
    $out
}

function Get-RowCounts([string]$Database) {
    $tables = Invoke-Sql "SELECT table_name FROM information_schema.tables WHERE table_schema = '$Database' AND table_type = 'BASE TABLE' ORDER BY table_name"
    $counts = [ordered]@{}
    foreach ($t in $tables) { $counts[$t] = [int](Invoke-Sql "SELECT COUNT(*) FROM ``$t``" $Database) }
    $counts
}

$created = $false
$failed = $false
try {
    $exists = Invoke-Sql "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = '$scratch'"
    if ([int]$exists -ne 0) { throw "$scratch already exists; drop it yourself after checking what it is." }
    Invoke-Sql "CREATE DATABASE ``$scratch`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci" | Out-Null
    $created = $true

    # Load the dump into the scratch database only (the dump has no USE line).
    # mysql reads the file itself ('source'), so no text passes through PowerShell's encoding.
    & $mysql "--defaults-extra-file=$options" --default-character-set=utf8mb4 -e "source $($File -replace '\\', '/')" $scratch
    if ($LASTEXITCODE -ne 0) { throw "Loading the backup failed" }

    $live = Get-RowCounts $db.Database
    $restored = Get-RowCounts $scratch
    $names = @($live.Keys) + @($restored.Keys) | Sort-Object -Unique
    $rows = foreach ($n in $names) {
        $a = if ($live.Contains($n)) { $live[$n] } else { 'missing' }
        $b = if ($restored.Contains($n)) { $restored[$n] } else { 'missing' }
        if ("$a" -ne "$b") { $failed = $true }
        [pscustomobject]@{ Table = $n; Live = $a; Restored = $b; Same = ("$a" -eq "$b") }
    }
    $rows | Format-Table -AutoSize | Out-String | Write-Output
    if ($failed) { Write-Output "Some tables differ (expected only if the app changed data after the backup)." }
    else { Write-Output "OK: the backup restores, and all $($names.Count) tables have the same row counts." }
} catch {
    $failed = $true
    Write-Output "FAILED: $($_.Exception.Message)"
} finally {
    if ($created) { Invoke-Sql "DROP DATABASE ``$scratch``" | Out-Null; Write-Output "Scratch database $scratch dropped." }
    Remove-Item $options -Force -ErrorAction SilentlyContinue
}
if ($failed) { exit 1 }
