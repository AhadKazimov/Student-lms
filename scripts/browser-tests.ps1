<#
.SYNOPSIS
  The browser tests (frontend\e2e): the whole app in a real Chrome, against a scratch database that is dropped afterwards.
.DESCRIPTION
  1. Builds the app (skip with -SkipBuild to use the jar in target\ as it is).
  2. Creates the scratch database lms_browser_tests (dropping an old one), never touching the real database.
  3. Starts the app against it on port 8082 with the sample data and random passwords; email stays off.
  4. Runs the tests in the installed Chrome. After a failure, the report is in frontend\playwright-report.
  5. Stops the app and drops the scratch database, also when something failed.
  Exit code 0 = every test passed.
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\browser-tests.ps1
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\browser-tests.ps1 -SkipBuild -Filter grades -Headed
#>
param(
    [int]$Port = 8082,
    [switch]$SkipBuild,
    [string]$Filter,
    [switch]$Headed,
    [string]$MySqlBin
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'DbSettings.ps1')

$scratch = 'lms_browser_tests'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$db = Read-LmsDbSettings -Root $root
if ($db.Database -eq $scratch) { throw 'The live database cannot be the scratch database.' }
if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) {
    throw "Port $Port is in use; pass another one with -Port."
}
$node = Get-Command node -ErrorAction SilentlyContinue
if (-not $node -and (Test-Path 'C:\Program Files\nodejs\node.exe')) { $node = Get-Command 'C:\Program Files\nodejs\node.exe' }
if (-not $node) { throw 'Node.js not found (winget install OpenJS.NodeJS.LTS).' }
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { (Get-Command java -ErrorAction Stop).Source }

if (-not $SkipBuild) {
    Write-Output 'Building the app'
    & (Join-Path $root 'mvnw.cmd') -q -f (Join-Path $root 'pom.xml') -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'The build failed.' }
}
$jar = Get-ChildItem (Join-Path $root 'target\student-lms-*.jar') -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $jar) { throw 'No jar in target\; run without -SkipBuild.' }
$playwright = Join-Path $root 'frontend\node_modules\@playwright\test\cli.js'
if (-not (Test-Path $playwright)) { throw 'The test library is missing; run npm ci in frontend\.' }

$mysql = Find-MySqlTool -Name 'mysql' -BinDir $MySqlBin
$opt = New-LmsOptionFile -Db $db
$appLog = Join-Path $root 'target\browser-tests-app.log'

function Invoke-Sql([string]$Sql) {
    & $mysql "--defaults-extra-file=$opt" -e $Sql
    if ($LASTEXITCODE -ne 0) { throw "mysql failed: $Sql" }
}

$settings = @{
    SPRING_DATASOURCE_URL      = "jdbc:mysql://$($db.Host):$($db.Port)/$scratch"
    SPRING_DATASOURCE_USERNAME = $db.User
    SPRING_DATASOURCE_PASSWORD = $db.Password
    SERVER_PORT                = "$Port"
    SPRING_JPA_SHOW_SQL        = 'false'
    APP_MAIL_ENABLED           = 'false'
    APP_SSO_ENABLED            = 'false'
    APP_JWT_SECRET             = "$([guid]::NewGuid())$([guid]::NewGuid())"
    APP_ADMIN_PASSWORD         = "admin-$([guid]::NewGuid())"
    APP_SAMPLE_DATA_PASSWORD   = "sample-$([guid]::NewGuid())"
    E2E_URL                    = "http://localhost:$Port"
}
$settings['SAMPLE_PASSWORD'] = $settings['APP_SAMPLE_DATA_PASSWORD']
$saved = @{}
foreach ($name in $settings.Keys) { $saved[$name] = [Environment]::GetEnvironmentVariable($name) }

$app = $null
$code = 1
try {
    Write-Output "Creating the scratch database $scratch"
    Invoke-Sql "DROP DATABASE IF EXISTS $scratch; CREATE DATABASE $scratch;"

    Write-Output "Starting the app on port $Port against $scratch (log: $appLog)"
    foreach ($name in $settings.Keys) { [Environment]::SetEnvironmentVariable($name, $settings[$name]) }
    $app = Start-Process -FilePath $java -ArgumentList '-jar', "`"$($jar.FullName)`"" -WorkingDirectory (Join-Path $root 'target') `
        -RedirectStandardOutput $appLog -RedirectStandardError "$appLog.err" -PassThru -WindowStyle Hidden
    $deadline = (Get-Date).AddMinutes(3)
    # Logged once the admin account and the sample data are in (config/ReadyLog.java).
    while (-not (Select-String -Path $appLog -SimpleMatch 'Student LMS is ready.' -Quiet -ErrorAction SilentlyContinue)) {
        if ($app.HasExited -or (Get-Date) -gt $deadline) { throw "The app did not start; see $appLog" }
        Start-Sleep -Milliseconds 500
    }

    Write-Output 'Running the browser tests'
    $testArgs = @($playwright, 'test')
    if ($Filter) { $testArgs += $Filter }
    if ($Headed) { $testArgs += '--headed' }
    Push-Location (Join-Path $root 'frontend')
    try { & $node.Source @testArgs; $code = $LASTEXITCODE } finally { Pop-Location }
} finally {
    if ($app -and -not $app.HasExited) {
        Write-Output 'Stopping the app'
        # The java on the PATH can be a launcher with the real Java as its child: stop the whole tree.
        & taskkill /PID $app.Id /T /F | Out-Null
        $app.WaitForExit()
    }
    foreach ($name in $saved.Keys) { [Environment]::SetEnvironmentVariable($name, $saved[$name]) }
    try {
        Invoke-Sql "DROP DATABASE IF EXISTS $scratch;"
        Write-Output "Dropped $scratch"
    } finally {
        Remove-Item $opt -Force -ErrorAction SilentlyContinue
    }
}
exit $code
