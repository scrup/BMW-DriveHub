# The two private Tailscale Serve handlers persist across Windows restarts.
param([switch]$Rebuild)
$ErrorActionPreference='Stop'
$domain=(tailscale status --json | ConvertFrom-Json).Self.DNSName.TrimEnd('.')
$serve=tailscale serve status --json | ConvertFrom-Json
foreach ($port in 443,8443) {
    $key="${domain}:$port"
    $local=if ($port -eq 443) {18443} else {18444}
    if ($serve.Web.$key.Handlers.'/'.Proxy -ne "http://127.0.0.1:$local" -or $serve.AllowFunnel.$key) {
        throw "Verifier Tailscale Serve prive sur $key"
    }
}
if ($Rebuild -or !(Test-Path "$PSScriptRoot\front\dist-private\index.html")) {
    & powershell.exe -NoProfile -File "$PSScriptRoot\api_gateway\tailscale\build-front.ps1"
    if ($LASTEXITCODE) {throw 'Compilation impossible'}
}
$listeners=@(Get-NetTCPConnection -State Listen -LocalPort 18443,18444 -ErrorAction SilentlyContinue)
if ($listeners.Count) {
    $owner=$listeners[0].OwningProcess
    $process=Get-CimInstance Win32_Process -Filter "ProcessId=$owner"
    if ($listeners.Count -ne 2 -or $listeners[1].OwningProcess -ne $owner -or $process.Name -ne 'node.exe' -or $process.CommandLine -notmatch ' tailscale/frontend\.mjs$') {
        throw 'Ports 18443/18444 occupes par un autre service.'
    }
} else {
    $child=Start-Process -FilePath (Get-Command node.exe).Source -ArgumentList 'tailscale/frontend.mjs' -WorkingDirectory "$PSScriptRoot\api_gateway" -WindowStyle Hidden -PassThru
    Start-Sleep -Seconds 2
    if ($child.HasExited) {throw 'Echec du relais HTTPS'}
}
foreach ($url in "https://$domain/","https://$domain/api/v1/vehicles","https://${domain}:8443/realms/car-platform/protocol/openid-connect/3p-cookies/step1.html") {
    $code=curl.exe --max-time 12 --noproxy '*' -sS -o NUL -w '%{http_code}' $url
    if ($code -ne '200') {throw "$url HTTP $code"}
    Write-Host "$url OK"
}
