$ErrorActionPreference='Stop'
$ip = & "$env:ProgramFiles\Tailscale\tailscale.exe" ip -4
if ($LASTEXITCODE -ne 0 -or !$ip) { throw 'Tailscale indisponible' }
foreach ($port in 8761,8083) {
    if (!(Get-NetTCPConnection -LocalAddress $ip -LocalPort $port -State Listen -ErrorAction SilentlyContinue)) {
        throw "Lancer le partage Tailscale avant Vehicle ($port)."
    }
}
if (Get-NetTCPConnection -LocalAddress 127.0.0.1 -LocalPort 8083 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Vehicle est deja actif.'
}
$env:JAVA_HOME='C:/Users/saify/Documents/Codex/2026-12-20/project-bmw-vehicle-catalogue-microservice-act/work/jdk-21.0.13.1+2'
$env:Path="$env:JAVA_HOME/bin;$env:Path"
$env:EUREKA_INSTANCE_HOSTNAME=$ip
$env:EUREKA_INSTANCE_IPADDRESS=$ip
$env:EUREKA_INSTANCE_PREFERIPADDRESS='true'
$env:EUREKA_SERVER_URL='http://127.0.0.1:8761/eureka/'
$env:SERVER_ADDRESS='127.0.0.1'
$env:SERVER_PORT='8083'
$null=Invoke-RestMethod "$($env:EUREKA_SERVER_URL)apps" -Headers @{Accept='application/json'}
& "$PSScriptRoot\..\services\vehicle-service\catalogue.ps1" run
