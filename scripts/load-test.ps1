<#
.SYNOPSIS
  The enrollment load test: the start of a term, against a scratch database that is dropped afterwards.
.DESCRIPTION
  1. Creates the scratch database lms_load (dropping an old one), never touching the real database.
  2. Starts the app against it on port 8081; Flyway builds the tables from the migrations.
  3. Loads load-test\seed.sql: 2,000 students and 40 sections of 30 places.
  4. Runs the Gatling simulation (Maven profile load-test): every student logs in and tries to enroll in three
     sections within a minute, many in the same popular ones. It fails if any request fails (anything but
     enrolled or "section full") or if 95% of enrollments take longer than half a second.
  5. Checks the data: no section over capacity, nobody enrolled twice.
  6. Stops the app and drops lms_load, also when something failed.
  Exit code 0 = everything held. The Gatling report is in target\gatling.
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\load-test.ps1
#>
param(
    [int]$Port = 8081,
    [int]$Seconds = 60,
    [string]$MySqlBin
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'DbSettings.ps1')

$scratch = 'lms_load'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$db = Read-LmsDbSettings -Root $root
if ($db.Database -eq $scratch) { throw "The live database cannot be the scratch database." }
$mysql = Find-MySqlTool -Name 'mysql' -BinDir $MySqlBin
$opt = New-LmsOptionFile -Db $db
$mvnw = Join-Path $root 'mvnw.cmd'
$appLog = Join-Path $root 'target\load-test-app.log'
New-Item -ItemType Directory -Force (Join-Path $root 'target') | Out-Null

function Invoke-Sql([string]$Sql, [string]$Database) {
    $sqlArgs = @("--defaults-extra-file=$opt", '-N', '-B')
    if ($Database) { $sqlArgs += $Database }
    $out = & $mysql @sqlArgs -e $Sql
    if ($LASTEXITCODE -ne 0) { throw "mysql failed: $Sql" }
    $out
}

$app = $null
$ok = $false
$saved = @{}
foreach ($name in 'SPRING_DATASOURCE_URL', 'SERVER_PORT', 'SPRING_JPA_SHOW_SQL') { $saved[$name] = [Environment]::GetEnvironmentVariable($name) }
try {
    Write-Output "Creating the scratch database $scratch"
    Invoke-Sql "DROP DATABASE IF EXISTS $scratch; CREATE DATABASE $scratch;" | Out-Null

    Write-Output "Starting the app on port $Port against $scratch (log: $appLog)"
    $env:SPRING_DATASOURCE_URL = "jdbc:mysql://$($db.Host):$($db.Port)/$scratch"
    $env:SERVER_PORT = "$Port"
    # Printing every SQL statement (on while developing) would slow the app down and measure the console.
    $env:SPRING_JPA_SHOW_SQL = 'false'
    $app = Start-Process -FilePath $mvnw -ArgumentList '-q', '-DskipFrontend=true', 'spring-boot:run' -WorkingDirectory $root `
        -RedirectStandardOutput $appLog -RedirectStandardError "$appLog.err" -PassThru -WindowStyle Hidden
    $deadline = (Get-Date).AddMinutes(4)
    $up = $false
    while ((Get-Date) -lt $deadline -and -not $app.HasExited) {
        try {
            Invoke-WebRequest -UseBasicParsing -Uri "http://localhost:$Port/api/auth/sso" -TimeoutSec 2 | Out-Null
            $up = $true
            break
        } catch { Start-Sleep -Seconds 2 }
    }
    if (-not $up) { throw "The app did not start; see $appLog" }

    Write-Output "Loading the test data"
    $seed = (Join-Path $root 'load-test\seed.sql') -replace '\\', '/'
    Invoke-Sql "source $seed" $scratch | Out-Null
    $first = [int](Invoke-Sql "SELECT MIN(id) FROM course_sections" $scratch)
    $students = [int](Invoke-Sql "SELECT COUNT(*) FROM students" $scratch)
    $sections = [int](Invoke-Sql "SELECT COUNT(*) FROM course_sections" $scratch)
    Write-Output "$students students, $sections sections"

    Write-Output "Running the simulation ($Seconds seconds)"
    & $mvnw -q -P load-test -DskipFrontend=true test-compile gatling:test "-Dlms.url=http://localhost:$Port" `
        "-Dlms.students=$students" "-Dlms.firstSection=$first" "-Dlms.sections=$sections" "-Dlms.seconds=$Seconds"
    $gatlingOk = ($LASTEXITCODE -eq 0)

    Write-Output "Checking the data"
    $counts = @{}
    foreach ($line in (Invoke-Sql (Get-Content -Raw (Join-Path $root 'load-test\verify.sql')) $scratch)) {
        $parts = $line -split "`t"
        $counts[$parts[0]] = [int]$parts[1]
        Write-Output ("  {0,-24} {1}" -f $parts[0], $parts[1])
    }
    $dataOk = $counts['sections_over_capacity'] -eq 0 -and $counts['double_enrollments'] -eq 0
    if (-not $dataOk) { Write-Output 'FAILED: a section is over capacity or someone is enrolled twice.' }
    if (-not $gatlingOk) { Write-Output 'FAILED: the simulation assertions did not hold (see the Gatling report in target\gatling).' }
    $ok = $gatlingOk -and $dataOk
} finally {
    if ($app -and -not $app.HasExited) {
        Write-Output 'Stopping the app'
        # The Maven wrapper starts Java as a child: stop the whole tree it started.
        & taskkill /PID $app.Id /T /F | Out-Null
    }
    foreach ($name in $saved.Keys) { [Environment]::SetEnvironmentVariable($name, $saved[$name]) }
    try {
        Invoke-Sql "DROP DATABASE IF EXISTS $scratch;" | Out-Null
        Write-Output "Dropped $scratch"
    } finally {
        Remove-Item $opt -Force -ErrorAction SilentlyContinue
    }
}
if ($ok) { Write-Output 'Load test passed.'; exit 0 } else { exit 1 }
