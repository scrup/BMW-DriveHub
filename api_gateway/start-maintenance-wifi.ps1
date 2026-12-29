# Run from any PowerShell terminal. Only the child process receives newly entered secrets.
param([switch]$EventProxy)
$ErrorActionPreference = 'Stop'
if (Get-NetTCPConnection -LocalPort 18080 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Gateway active sur 18080. Arreter uniquement cette Gateway avant la relance.'
}
function Read-GatewaySecret([string]$Label) {
    $entry = Read-Host $Label -AsSecureString
    try {
        $text = [System.Net.NetworkCredential]::new('', $entry).Password
        if ([string]::IsNullOrWhiteSpace($text)) { throw "Valeur obligatoire pour $Label." }
        return $text
    } finally {
        $entry.Dispose()
    }
}
$route = Find-NetRoute -RemoteIPAddress 192.168.0.151 | Where-Object IPAddress -eq '192.168.0.152'
if (!$route -or $route.InterfaceAlias -ne 'WiFi' -or
    (Get-NetConnectionProfile -InterfaceIndex $route.InterfaceIndex).Name -ne 'Garfield 2') {
    throw 'Reseau ou route Wi-Fi non conforme.'
}
$info = New-Object System.Diagnostics.ProcessStartInfo
$info.FileName = (Get-Command node.exe -CommandType Application | Select-Object -First 1).Source
$info.Arguments = 'src/server.js'
$info.WorkingDirectory = $PSScriptRoot
$info.UseShellExecute = $false
$info.EnvironmentVariables['PORT'] = '18080'
$info.EnvironmentVariables['RUST_SERVICE_URL'] = 'http://192.168.0.161:3006'
$info.EnvironmentVariables['RESERVATION_SERVICE_URL'] = 'http://192.168.0.162:3001'
$info.EnvironmentVariables['NODE_ENV'] = 'development'
$info.EnvironmentVariables['EVENT_SERVICE_URL'] = 'http://192.168.0.188:18084'
$info.EnvironmentVariables['EVENT_DEV_WIFI'] = 'Garfield 2'
$info.EnvironmentVariables['EVENT_AUTH_MODE'] = 'public'
$info.EnvironmentVariables['EVENT_ALLOW_HTTP_PROXY'] = 'false'
$info.EnvironmentVariables['MAINTENANCE_AUTH_MODE'] = 'proxy'
$info.EnvironmentVariables['MAINTENANCE_SERVICE_URL'] = 'http://192.168.0.151:8084'
$info.EnvironmentVariables['MAINTENANCE_DEV_WIFI'] = 'Garfield 2'
$info.EnvironmentVariables['MAINTENANCE_ALLOW_HTTP_PROXY'] = 'true'
Write-Warning 'Wi-Fi de developpement, HTTP en clair : Fidelity .161, Reservation .162, Maintenance .151.'
$secrets = [ordered]@{
    AUTH_PROXY_SECRET = 'Secret Fidelity partage avec Azza'
    RESERVATION_PROXY_SECRET = 'Secret Reservation'
    MAINTENANCE_PROXY_SECRET = 'Nouveau secret Maintenance partage avec Mariem'
}
if ($EventProxy) {
    Write-Warning 'Secret Event en clair sur Garfield 2 vers 192.168.0.188:18084.'
    $info.EnvironmentVariables['EVENT_AUTH_MODE'] = 'proxy'
    $info.EnvironmentVariables['EVENT_ALLOW_HTTP_PROXY'] = 'true'
    $secrets['EVENT_PROXY_SECRET'] = 'Secret distinct partage avec Event'
}
try {
    foreach ($name in $secrets.Keys) {
        if ([string]::IsNullOrWhiteSpace($info.EnvironmentVariables[$name])) {
            $info.EnvironmentVariables[$name] = Read-GatewaySecret $secrets[$name]
        }
    }
    $value = $info.EnvironmentVariables['MAINTENANCE_PROXY_SECRET']
    if ($value -notmatch '^[!-~]{32,}$' -or
        $value -cin @($info.EnvironmentVariables['AUTH_PROXY_SECRET'], $info.EnvironmentVariables['RESERVATION_PROXY_SECRET'])) {
        throw 'Secret Maintenance distinct requis (32 caracteres ASCII imprimables minimum, sans espace).'
    }
    if ($EventProxy) {
        $eventSecret = $info.EnvironmentVariables['EVENT_PROXY_SECRET']
        if ($eventSecret -notmatch '^[!-~]{32,}$' -or
            $eventSecret -cin @($value, $info.EnvironmentVariables['AUTH_PROXY_SECRET'], $info.EnvironmentVariables['RESERVATION_PROXY_SECRET'])) {
            throw 'Secret Event distinct requis (32 caracteres ASCII imprimables minimum, sans espace).'
        }
    }
    $gateway = [System.Diagnostics.Process]::Start($info)
} finally {
    $eventSecret = $null
    $value = $null
    foreach ($name in $secrets.Keys) { $info.EnvironmentVariables.Remove($name) }
}
try {
    while (!$gateway.WaitForExit(500)) { }
} finally {
    if (!$gateway.HasExited) { $gateway.Kill() }
    $gateway.Dispose()
}
