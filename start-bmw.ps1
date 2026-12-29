[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('WiFi','Tailscale')][string]$Mode,
    [switch]$EventProxy,
    [switch]$Plan
)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\bmw-common.ps1"
$address=Get-BmwAddress $Mode
if (!$address) { throw "Reseau $Mode non disponible. WiFi exige Garfield 2 sur 192.168.0.152. Aucun changement." }
$actual=Get-BmwGatewayMode
if ($actual -ne 'Absent' -and $actual -ne $Mode) {
    throw "Gateway $actual sur 18080. Verifier et fermer l'ancienne Gateway avant de changer de mode."
}
if ((Test-BmwTcp '127.0.0.1' 8083) -and (Read-BmwEndpoint "$registry/VEHICLE-CATALOGUE-SERVICE").application -and !(Test-BmwRegistration $address)) {
    throw "Vehicle deja actif mais annonce incorrecte. Verifier check-bmw.ps1 avant de relancer Vehicle."
}
if ($Mode -eq 'Tailscale') {
    & node "$gateway\tailscale\run.js" Ready
    if ($LASTEXITCODE) {throw 'Verifier le profil Tailscale.'}
}
$logs=Join-Path $env:LOCALAPPDATA 'BMWDriveHub\logs'
if (!$Plan) {New-Item -ItemType Directory -Path $logs -Force | Out-Null}
function Start-BmwPart($Name,$Test,$Program,$Arguments,$Directory,[switch]$Interactive) {
    if (& $Test) {Write-Host "[OK] $Name deja actif"; return}
    if ($Plan) {Write-Host "[PLAN] Demarrer $Name"; return}
    Write-Host "[...] $Name"
    $options=@{FilePath=$Program;ArgumentList=$Arguments;WorkingDirectory=$Directory;PassThru=$true}
    if (!$Interactive) {
        $options.WindowStyle='Hidden'
        $options.RedirectStandardOutput="$logs\$Name.log"
        $options.RedirectStandardError="$logs\$Name.err"
    }
    $child=Start-Process @options
    $end=(Get-Date).AddMinutes(3)
    do {
        Start-Sleep -Seconds 2
        if (& $Test) {Write-Host "[OK] $Name"; return}
        if ($child.HasExited) {break}
    } while ((Get-Date) -lt $end)
    throw "$Name indisponible. Verifier le terminal ou $logs\$Name.err et $Name.log."
}
$ps="$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
$node=(Get-Command node.exe).Source
$previousJava=$env:JAVA_HOME
$previousPath=$env:Path
$oldUrl=$env:VITE_API_GATEWAY_URL
$oldPreview=$env:VITE_USE_PREVIEW_DATA
try {
    $env:JAVA_HOME=$jdk
    $env:Path="$jdk\bin;$previousPath"
    if (!(Test-Path "$jdk\bin\java.exe")) {throw 'JDK 21 introuvable.'}
    if (!(Test-Path "$kc\data\h2\keycloakdb.mv.db") -and !(Read-BmwEndpoint $auth).issuer) {
        throw 'Base Keycloak locale absente. Aucune initialisation automatique.'
    }
    Start-BmwPart Keycloak { (Read-BmwEndpoint $auth).issuer } $env:ComSpec '/d /c bin\kc.bat start-dev --http-host=127.0.0.1 --http-port=8081' $kc
    Start-BmwPart Eureka { (Read-BmwEndpoint $registry).applications } $env:ComSpec '/d /c mvnw.cmd spring-boot:run' "$repo\infra\eureka-server"
    $users="$repo\services\user-management-service"
    $userHealth={ (Read-BmwEndpoint 'http://127.0.0.1:8082/health').status -in 'ok','NOT_CONFIGURED' }
    try {
        Start-BmwPart UserManagement $userHealth $ps '-NoProfile -File .\start-local.ps1' $users
        if ((Read-BmwEndpoint 'http://127.0.0.1:8082/health').status -eq 'NOT_CONFIGURED') {
            Write-Warning 'User Management actif, acces annuaire bloque : compte de service non configure.'
        }
    } catch { Write-Warning "User Management : $($_.Exception.Message)" }
    if (!(Test-BmwTcp '127.0.0.1' 55432)) {
        if ($Plan) {Write-Host '[PLAN] Demarrer PostgreSQL'}
        else { & "$repo\services\vehicle-service\catalogue.ps1" start }
    }
    else {Write-Host '[OK] PostgreSQL deja actif (TCP)'}
    $relayTest={
        $ports=Get-NetTCPConnection -LocalAddress $address -State Listen -LocalPort 8761,8083 -ErrorAction SilentlyContinue
        if ($ports -and @($ports).Count -ne 2) {throw 'Partage incomplet. Verifier les ports 8761 et 8083.'}
        return (@($ports | Where-Object {$_}).Count -eq 2)
    }
    $vehicleTest={ $null -ne (Read-BmwEndpoint $catalogue).total }
    if ($Mode -eq 'Tailscale') {
        Start-BmwPart Partage $relayTest $node 'tailscale/run.js Share' $gateway
        Start-BmwPart Vehicle $vehicleTest $ps '-NoProfile -File .\start-vehicle-tailscale.ps1' $gateway
        $argsGateway='-NoProfile -File .\start-tailscale.ps1 -Action Gateway -Port 18080'
    } else {
        Start-BmwPart PartageWiFi { (& $relayTest) -and (& $vehicleTest) } $ps '-NoProfile -File .\Partager.ps1' $wifi
        $argsGateway='-NoProfile -File .\start-maintenance-wifi.ps1'
    }
    if (!$Plan) {
        $end=(Get-Date).AddSeconds(90)
        while (!(Test-BmwRegistration $address)) {
            if ((Get-Date) -ge $end) {throw "Annonce Vehicle sur $address absente."}
            Start-Sleep -Seconds 3
        }
    }
    if ($EventProxy) {$argsGateway+=' -EventProxy'}
    if ($actual -ne 'Absent' -and $EventProxy) {Write-Warning 'Gateway conservee. Relancer la Gateway pour changer le mode Event.'}
    Start-BmwPart Gateway { (Read-BmwEndpoint $health).status -eq 'ok' } $ps $argsGateway $gateway -Interactive
    $env:VITE_API_GATEWAY_URL='http://localhost:18080'
    $env:VITE_USE_PREVIEW_DATA='false'
    Start-BmwPart Frontend { (Read-BmwEndpoint $front) -match 'id="root"' } $node 'node_modules/vite/bin/vite.js --host 127.0.0.1 --port 3000 --strictPort' "$repo\front"
    if (!$Plan) {Write-Host "http://localhost:3000 | Journaux : $logs"; & "$repo\check-bmw.ps1" -Mode $Mode}
} finally {
    $env:JAVA_HOME=$previousJava
    $env:Path=$previousPath
    $env:VITE_API_GATEWAY_URL=$oldUrl
    $env:VITE_USE_PREVIEW_DATA=$oldPreview
}
