# Activate Fidelity only after a read-only check. Run in a dedicated PowerShell window.
param([Parameter(Mandatory)][string]$ExpectedIP,[switch]$CheckOnly,[string]$ReclamationIP)
$ErrorActionPreference='Stop'
$peers=Get-Content "$PSScriptRoot\tailscale\peers.local.json" -Raw | ConvertFrom-Json
if ($ExpectedIP -notmatch '^100\.\d+\.\d+\.\d+$' -or $peers.fidelity.ip -ne $ExpectedIP) {throw 'Verifier IP Fidelity.'}
if ($peers.reservation -or $peers.maintenance -or $peers.event) {throw 'Utiliser le lanceur multi-services start-tailscale.ps1.'}
& "$PSScriptRoot\start-tailscale.ps1" -Action Check
function Test-FidelityTiers([string]$Secret) {
    $request=[Net.HttpWebRequest]::Create("http://${ExpectedIP}:3006/api/loyalty/tiers")
    $request.AllowAutoRedirect=$false
    $request.Proxy=$null
    $request.Timeout=6000
    if ($Secret) {$request.Headers['x-internal-auth-secret']=$Secret}
    $response=$null
    try {
        try {$response=$request.GetResponse()} catch [Net.WebException] {
            $response=$_.Exception.Response
            if (!$response) {throw}
        }
        return [int]$response.StatusCode
    } finally {if ($response) {$response.Dispose()}}
}
$code=Test-FidelityTiers
if ($code -ne 401) {throw "Fidelity HTTP $code sans secret (401 attendu). Verifier AUTH_PROXY_SECRET cote Rust. Gateway inchangee."}
if ($CheckOnly) {Write-Host 'Fidelity demande une authentification (401).';return}
$listener=Get-NetTCPConnection -LocalAddress 127.0.0.1 -LocalPort 18080 -State Listen
$gateway=Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($gateway.Name -ne 'node.exe' -or $gateway.CommandLine -notmatch ' tailscale/run\.js Gateway$') {throw 'Gateway Tailscale non identifiee.'}
$oldClaims=$env:RECLAMATION_PROXY_SECRET
$switches=@{}
if ($ReclamationIP) {
    if ($peers.reclamation.ip -ne $ReclamationIP -or $peers.reclamation.port -ne 3005) {throw 'Verifier le pair Reclamation'}
    $health=Invoke-RestMethod "http://${ReclamationIP}:3005/health" -MaximumRedirection 0 -TimeoutSec 6
    if ($health.service -ne 'reclamation-service' -or $health.database -ne 'connected') {throw 'Reclamation indisponible'}
}
$old=$env:AUTH_PROXY_SECRET
$oldMode=$env:BMW_FIDELITY_HEALTH_ONLY
$entry=Read-Host 'Secret Fidelity partage avec le service Rust' -AsSecureString
try {
    $value=[Net.NetworkCredential]::new('', $entry).Password
    if ([string]::IsNullOrWhiteSpace($value)) {throw 'Secret requis.'}
    $code=Test-FidelityTiers $value
    if ($code -ne 200) {throw "Fidelity HTTP $code. Gateway inchangee."}
    if ($ReclamationIP) {
        $inputSecret=Read-Host 'Secret Reclamation de Rayen (AUTH_PROXY_SECRET de son service)' -AsSecureString
        try { $claims=[Net.NetworkCredential]::new('', $inputSecret).Password } finally { $inputSecret.Dispose() }
        if ($claims -notmatch '^[!-~]{32,}$' -or $claims -ceq $value) {throw 'Secret Reclamation invalide ou reutilise. Gateway inchangee.'}
        $env:RECLAMATION_PROXY_SECRET=$claims
        $switches.ReclamationProxy=$true
    }
    $current=Get-CimInstance Win32_Process -Filter "ProcessId=$($gateway.ProcessId)"
    if (!$current -or $current.CreationDate -ne $gateway.CreationDate) {throw 'Gateway modifiee entre temps.'}
    $env:AUTH_PROXY_SECRET=$value
    $env:BMW_FIDELITY_HEALTH_ONLY='0'
    Stop-Process -Id $gateway.ProcessId
    Wait-Process -Id $gateway.ProcessId -Timeout 5 -ErrorAction SilentlyContinue
    try {& "$PSScriptRoot\start-tailscale.ps1" -Action Gateway -Port 18080 @switches}
    catch {
        Write-Warning 'Echec du lancement. Retour en supervision seule.'
        & "$PSScriptRoot\start-tailscale.ps1" -Action Gateway -Port 18080 -FidelityHealthOnly
    }
} finally {
    $claims=$null
    $env:RECLAMATION_PROXY_SECRET=$oldClaims
    $entry.Dispose()
    $value=$null
    $env:AUTH_PROXY_SECRET=$old
    $env:BMW_FIDELITY_HEALTH_ONLY=$oldMode
}
