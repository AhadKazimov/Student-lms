# Shared by backup.ps1 and restore-check.ps1: reads the database settings the app uses and
# writes the password to a temporary option file, so it never appears on a command line.

function Read-LmsDbSettings {
    param([string]$Root)
    $props = @{}
    foreach ($file in @("$Root\src\main\resources\application.properties",
                        "$Root\src\main\resources\application-local.properties",
                        "$Root\application-local.properties")) {
        if (Test-Path $file) {
            foreach ($line in Get-Content $file) {
                if ($line -match '^\s*([^#=\s]+)\s*=\s*(.*)$') { $props[$Matches[1]] = $Matches[2].Trim() }
            }
        }
    }
    if ($env:SPRING_DATASOURCE_PASSWORD) { $props['spring.datasource.password'] = $env:SPRING_DATASOURCE_PASSWORD }
    $url = $props['spring.datasource.url']
    if ($url -notmatch '^jdbc:mysql://([^:/]+)(?::(\d+))?/([^?]+)') { throw "Cannot read spring.datasource.url: $url" }
    [pscustomobject]@{
        Host     = $Matches[1]
        Port     = if ($Matches[2]) { $Matches[2] } else { '3306' }
        Database = $Matches[3]
        User     = $props['spring.datasource.username']
        Password = $props['spring.datasource.password']
    }
}

function New-LmsOptionFile {
    param($Db)
    $file = [System.IO.Path]::GetTempFileName()
    # Quote the password so characters like # and ; are kept.
    $pw = ($Db.Password -replace '\\', '\\\\') -replace '"', '\"'
    Set-Content -Path $file -Encoding ascii -Value @(
        '[client]', "host=$($Db.Host)", "port=$($Db.Port)", "user=$($Db.User)", "password=`"$pw`"")
    $file
}

function Find-MySqlTool {
    param([string]$Name, [string]$BinDir)
    if ($BinDir) { return Join-Path $BinDir "$Name.exe" }
    $cmd = Get-Command $Name -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $default = "C:\Program Files\MySQL\MySQL Server 8.0\bin\$Name.exe"
    if (Test-Path $default) { return $default }
    throw "$Name not found. Pass -MySqlBin 'C:\path\to\mysql\bin'."
}
