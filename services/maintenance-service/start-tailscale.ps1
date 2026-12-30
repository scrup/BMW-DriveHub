param(
    [string]$EurekaServerUrl = "http://100.102.13.71:8761/eureka/",
    [string[]]$AllowedPeerIp = @("100.102.13.71"),
    [switch]$ApplyFirewallRule,
    [switch]$Restart
)

$ErrorActionPreference = "Stop"
$ServiceDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$Mvnw = Join-Path $ServiceDir "..\vehicle-service\mvnw.cmd"

if (-not (Test-Path $Mvnw)) {
    throw "Maven wrapper introuvable : $Mvnw"
}

$Tailscale = Get-Command tailscale.exe -ErrorAction SilentlyContinue |
    Select-Object -ExpandProperty Source -First 1
if (-not $Tailscale) {
    $candidate = Join-Path $env:ProgramFiles "Tailscale\tailscale.exe"
    if (Test-Path $candidate) { $Tailscale = $candidate }
}
if (-not $Tailscale) {
    throw "Tailscale est introuvable. Aucun logiciel n'a été installé par ce script."
}

$tailStatus = (& $Tailscale status --json | ConvertFrom-Json)
if ($tailStatus.BackendState -ne "Running") {
    throw "Tailscale n'est pas connecté (état=$($tailStatus.BackendState)). Connecte Tailscale puis relance ce script."
}

$tailscaleIp = (& $Tailscale ip -4).Trim()
if ($tailscaleIp -notmatch '^100\.(6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7])\.\d{1,3}\.\d{1,3}$') {
    throw "Tailscale n'a pas renvoyé une adresse IPv4 du réseau Tailscale."
}

$peerCount = 0
if ($tailStatus.Peer) { $peerCount = $tailStatus.Peer.PSObject.Properties.Count }
if ($peerCount -eq 0) {
    Write-Warning "Aucun pair Tailscale n'est actuellement visible. Les URL distantes doivent être retestées avant la validation Eureka."
}

foreach ($peer in $AllowedPeerIp) {
    $parsed = $null
    if (-not [System.Net.IPAddress]::TryParse($peer, [ref]$parsed)) {
        throw "Adresse de pair invalide : $peer"
    }
}

if ($ApplyFirewallRule) {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = [Security.Principal.WindowsPrincipal]::new($identity)
    if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw "Relance PowerShell en administrateur pour créer la règle pare-feu."
    }

    $ruleName = "BMW DriveHub Maintenance 8084 Tailscale"
    $existingRule = Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue
    $ruleParams = @{
        DisplayName  = $ruleName
        Direction    = "Inbound"
        Action       = "Allow"
        Enabled      = "True"
        Protocol     = "TCP"
        LocalPort    = 8084
        LocalAddress = $tailscaleIp
        RemoteAddress = $AllowedPeerIp
        Profile      = "Any"
    }
    if ($existingRule) {
        Set-NetFirewallRule -DisplayName $ruleName -Enabled True -Action Allow -Profile Any | Out-Null
        Set-NetFirewallAddressFilter -AssociatedNetFirewallRule $existingRule -LocalAddress $tailscaleIp -RemoteAddress $AllowedPeerIp | Out-Null
        Set-NetFirewallPortFilter -AssociatedNetFirewallRule $existingRule -Protocol TCP -LocalPort 8084 | Out-Null
    } else {
        New-NetFirewallRule @ruleParams | Out-Null
    }
    Write-Host "Règle pare-feu appliquée : TCP/8084, adresse locale $tailscaleIp, pairs autorisés $($AllowedPeerIp -join ', ')."
} else {
    Write-Host "Aucune règle pare-feu n'a été modifiée. Pour appliquer la règle limitée aux pairs autorisés : -ApplyFirewallRule"
}

# Load only the ignored local environment file; never print its values.
$envFile = Join-Path $ServiceDir ".env.local"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $separator = $line.IndexOf("=")
            if ($separator -gt 0) {
                $key = $line.Substring(0, $separator).Trim()
                $value = $line.Substring($separator + 1).Trim().Trim('"').Trim("'")
                if (-not [Environment]::GetEnvironmentVariable($key, "Process")) {
                    [Environment]::SetEnvironmentVariable($key, $value, "Process")
                }
            }
        }
    }
}

$env:SPRING_PROFILES_ACTIVE = "tailscale"
$env:SERVER_ADDRESS = "0.0.0.0"
$env:SERVER_PORT = "8084"
$env:TAILSCALE_IP = $tailscaleIp
$env:EUREKA_SERVER_URL = $EurekaServerUrl
$env:EUREKA_INSTANCE_IP = $tailscaleIp
$env:EUREKA_INSTANCE_HOSTNAME = $tailscaleIp
$env:MAINTENANCE_AUTH_MODE = if ($env:MAINTENANCE_AUTH_MODE) { $env:MAINTENANCE_AUTH_MODE } else { "proxy" }
if ($env:MAINTENANCE_AUTH_MODE -eq "proxy" -and
    ([string]::IsNullOrWhiteSpace($env:MAINTENANCE_PROXY_SECRET) -or $env:MAINTENANCE_PROXY_SECRET.Length -lt 32)) {
    throw "MAINTENANCE_PROXY_SECRET est absent ou trop court dans l'environnement local. Sa valeur ne sera pas affichée."
}
# The Tailscale profile uses the Eureka service ID, never a fixed local vehicle URL.
Remove-Item Env:VEHICLE_CATALOGUE_SERVICE_URL -ErrorAction SilentlyContinue

$listeners = Get-NetTCPConnection -LocalPort 8084 -State Listen -ErrorAction SilentlyContinue |
    Select-Object -ExpandProperty OwningProcess -Unique
if ($listeners) {
    if (-not $Restart) {
        throw "Le port 8084 est déjà utilisé. Relance avec -Restart pour arrêter uniquement l'instance de maintenance."
    }
    foreach ($processId in $listeners) {
        Stop-Process -Id $processId -Force
    }
    Start-Sleep -Seconds 2
}

Write-Host "Démarrage maintenance-service sur ${tailscaleIp}:8084 avec le profil tailscale. MongoDB reste local et n'est pas exposé par ce script."
Push-Location $ServiceDir
try {
    & $Mvnw spring-boot:run
} finally {
    Pop-Location
}
