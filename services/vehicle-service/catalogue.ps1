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
$oldRabbit = $env:RABBIT_VEHICLE_CATALOGUE_PASSWORD
$oldPublish = $env:VEHICLE_STOCK_PUBLISH
$oldPassword = $env:DB_PASSWORD
$oldUser = $env:DB_USER
$oldUrl = $env:DB_URL
Push-Location $PSScriptRoot
try {
    if (!$oldRabbit -and $oldPublish -ne 'false' -and (Get-Command wsl.exe -ErrorAction SilentlyContinue)) {
        $running = (& wsl.exe --list --running --quiet 2>$null) -replace "\x00",""
        if ($running -contains 'Ubuntu') {
            $value = & wsl.exe -d Ubuntu -- python3 -I -B -c "import pathlib,json; p=pathlib.Path.home()/'.config/drivehub-lab/rabbit.json'; print(json.loads(p.read_text())['RABBIT_VEHICLE_CATALOGUE_PASSWORD'] if p.is_file() and p.stat().st_mode & 0o077 == 0 else '')" 2>$null
            if ($LASTEXITCODE -eq 0 -and $value -cmatch '^[a-f0-9]{64}$') {
                $env:RABBIT_VEHICLE_CATALOGUE_PASSWORD = $value
            }
            $value = $null
        }
    }
    if (!$oldPublish) {
        if ($env:RABBIT_VEHICLE_CATALOGUE_PASSWORD) { $env:VEHICLE_STOCK_PUBLISH = 'true' }
        else { Write-Warning 'RabbitMQ indisponible. Alertes conservees en base. Relancer Vehicle apres le broker.' }
    }
    $env:DB_USER = $credential.UserName
    $env:DB_PASSWORD = $credential.GetNetworkCredential().Password
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:55432/bmw_catalogue_db'
    & .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
    if ($LASTEXITCODE) { throw 'Spring Boot failed' }
} finally {
    $env:RABBIT_VEHICLE_CATALOGUE_PASSWORD = $oldRabbit
    $env:VEHICLE_STOCK_PUBLISH = $oldPublish
    $env:DB_PASSWORD = $oldPassword
    $env:DB_USER = $oldUser
    $env:DB_URL = $oldUrl
    Pop-Location
}
