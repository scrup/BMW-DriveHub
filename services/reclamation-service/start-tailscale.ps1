param(
    [switch]$StartDocker
)

$ErrorActionPreference = 'Stop'
$remoteHost = '100.102.13.71'
$requiredPorts = @(8761, 8083, 18090, 18080)

$tailscale = Get-Command tailscale -ErrorAction SilentlyContinue
if (-not $tailscale) {
    throw 'Tailscale CLI introuvable. Installez ou démarrez Tailscale, puis relancez ce script.'
}

$tailscaleStatus = & $tailscale.Source status 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Tailscale ne répond pas: $tailscaleStatus"
}

$localIp = (& $tailscale.Source ip -4).Trim()
if ($LASTEXITCODE -ne 0 -or -not $localIp) {
    throw 'Impossible de récupérer une adresse IPv4 Tailscale.'
}

Write-Host "IP Tailscale locale : $localIp" -ForegroundColor Green
Write-Host "Checking $remoteHost (no firewall rules will be changed)."

$portResults = foreach ($port in $requiredPorts) {
    $reachable = Test-NetConnection -ComputerName $remoteHost -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue
    [pscustomobject]@{
        Port = $port
        Service = switch ($port) {
            8761 { 'Eureka' }
            8083 { 'Vehicle Catalogue' }
            18090 { 'Spring Cloud Gateway' }
            18080 { 'Gateway Node.js' }
        }
        Reachable = $reachable
    }
}
$portResults | Format-Table -AutoSize

if ($StartDocker) {
    $env:TAILSCALE_IP = $localIp
    Push-Location $PSScriptRoot
    try {
        docker compose -f docker-compose.full.yml up --build -d
        if ($LASTEXITCODE -ne 0) { throw 'Échec du démarrage Docker Compose.' }
    }
    finally {
        Pop-Location
        Remove-Item Env:TAILSCALE_IP -ErrorAction SilentlyContinue
    }
}
