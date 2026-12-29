param([ValidateSet('start','stop','status','sql','run')][string]$Action = 'run')
$ErrorActionPreference = 'Stop'
$root = Join-Path $env:LOCALAPPDATA 'BMWCatalogue'
$bin = Join-Path $root 'pgsql\bin'
$data = Join-Path $root 'data'
$ctl = Join-Path $bin 'pg_ctl.exe'

if ($Action -eq 'status') {
    & $ctl -D $data status
    return
}
if ($Action -eq 'stop') {
    & $ctl -D $data -m fast -w stop
    if ($LASTEXITCODE) { throw 'PostgreSQL stop failed' }
    return
}
& $ctl -D $data status | Out-Null
if ($LASTEXITCODE -eq 3) {
    & $ctl -D $data -l "$root\postgres.log" -w start
    if ($LASTEXITCODE) { throw 'PostgreSQL start failed' }
} elseif ($LASTEXITCODE) { throw 'Cannot determine PostgreSQL status' }
if ($Action -eq 'start') { return }

$credential = Import-Clixml "$root\app.xml"
if ($Action -eq 'sql') {
    $old = $env:PGPASSWORD
    try {
        $env:PGPASSWORD = $credential.GetNetworkCredential().Password
        & "$bin\psql.exe" -X -w -h 127.0.0.1 -p 55432 -U $credential.UserName -d bmw_catalogue_db
    } finally { $env:PGPASSWORD = $old }
    return
}
$oldPassword = $env:DB_PASSWORD
$oldUser = $env:DB_USER
$oldUrl = $env:DB_URL
Push-Location $PSScriptRoot
try {
    $env:DB_USER = $credential.UserName
    $env:DB_PASSWORD = $credential.GetNetworkCredential().Password
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:55432/bmw_catalogue_db'
    & .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
    if ($LASTEXITCODE) { throw 'Spring Boot failed' }
} finally {
    $env:DB_PASSWORD = $oldPassword
    $env:DB_USER = $oldUser
    $env:DB_URL = $oldUrl
    Pop-Location
}
