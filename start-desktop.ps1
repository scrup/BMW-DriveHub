param([ValidateSet('Tailscale','WiFi')]$Mode='Tailscale',[switch]$Stop,[switch]$Status,[switch]$SpringOnly)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\bmw-common.ps1"
Set-Location $PSScriptRoot
$env:Path="$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin;$env:Path"
$env:BMW_ADDRESS='127.0.0.1'
$env:BMW_ACTIVE_PEERS=''
$root="$env:LOCALAPPDATA\BMWCatalogue"
$file="$root\desktop-bridge.json"
function Invoke-BmwCompose {
    & docker --context desktop-linux compose -f compose.desktop.yaml @args
    if($LASTEXITCODE){throw 'Docker Desktop compose failed'}
}
function Get-BmwBridge {
    if(Test-Path $file){
        $b=Get-Content $file -Raw|ConvertFrom-Json
        $proc=Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$b.pid)"
        if($proc.Name -eq 'node.exe' -and $proc.CommandLine -like '*desktop-bridge.mjs*'){return $b}
    }
}
function Set-BmwRuntime($service,$values){
    $lines=foreach($key in $values.Keys){
        $v=$values[$key]
        if($v -is [securestring]){$v=[Net.NetworkCredential]::new('', $v).Password}
        if(!$v){throw "Missing $key"}
        $key+':'+[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$v))
    }
    $lines | docker --context desktop-linux compose -f compose.desktop.yaml exec -T $service sh /boot.sh inject
    if($LASTEXITCODE){throw "Initialisation $service"}
}
if($SpringOnly -and ($Stop -or $Status -or !(Test-BmwTcp 127.0.0.1 8081) -or !(Get-BmwBridge))){
    throw 'SpringOnly requires an active desktop stack.'
}
if($Status){Invoke-BmwCompose ps -a;return}
$bridge=Get-BmwBridge
if($Stop){
    Invoke-BmwCompose stop
    if($bridge){Stop-Process -Id $bridge.pid}
    $wifiRelay=Get-CimInstance Win32_Process -Filter "Name='node.exe'" |Where-Object {$_.CommandLine -like "*$wifi\partage.cjs*desktop-wifi*"}
    foreach($item in $wifiRelay){Stop-Process -Id $item.ProcessId}
    return
}
$env:BMW_ADDRESS=Get-BmwAddress $Mode
if(!$env:BMW_ADDRESS){throw "Reseau $Mode indisponible"}
if(Test-BmwTcp 127.0.0.1 55432){throw 'PostgreSQL Windows actif. Verifier la copie avant de basculer.'}
$keys=Import-Clixml "$root\identity\desktop-peers.xml"
$mq=Import-Clixml "$root\identity\desktop-rabbit.xml"
$db=Import-Clixml "$root\app.xml"
$client=Import-Clixml "$root\identity\user-management.xml"
if($client.UserName -ne 'car-platform-user-management' -or $db.UserName -ne 'bmw_catalogue_app'){throw 'Compte inattendu'}
if(!(Test-BmwTcp 127.0.0.1 8081)){
    if(!(Test-Path "$kc\data\h2\keycloakdb.mv.db")){throw 'Keycloak Windows absent'}
    $env:JAVA_HOME=$jdk
    Start-Process $env:ComSpec -WorkingDirectory $kc -ArgumentList '/d /c bin\kc.bat start-dev --http-host=127.0.0.1 --http-port=8081' -WindowStyle Hidden
}
for($i=0;$i -lt 60 -and !(Read-BmwEndpoint ($auth.Replace('127.0.0.1','localhost'))).issuer;$i++){Start-Sleep 2}
if((Read-BmwEndpoint ($auth.Replace('127.0.0.1','localhost'))).issuer -ne 'http://localhost:8081/realms/car-platform'){throw 'Issuer Keycloak inattendu'}
if($bridge -and ($bridge.ip -ne $env:BMW_ADDRESS -or $bridge.mode -ne $Mode)){throw 'Utiliser -Stop avant de changer de reseau'}
if(!(Test-Path "$repo\front\dist-desktop\index.html")){
    throw 'Build the local frontend first: .\infra\docker\build-desktop.ps1'
}
if(!$bridge){
    if($Mode -eq 'WiFi'){
        Start-Process node.exe -ArgumentList ('"'+$wifi+'\partage.cjs" 192.168.0.152 desktop-wifi') -WindowStyle Hidden
    }
    $child=Start-Process node.exe -WorkingDirectory "$repo\api_gateway" -ArgumentList ('tailscale/desktop-bridge.mjs '+$Mode+' "'+$file+'"') -WindowStyle Hidden -RedirectStandardError "$root\desktop-bridge.err" -PassThru
        for($i=0;$i -lt 20;$i++){
        Start-Sleep -Milliseconds 500
        if($child.HasExited -or (Get-BmwBridge)){break}
    }
    $bridge=Get-BmwBridge
    if(!$bridge -or $bridge.pid -ne $child.Id){throw "Verifier $root\desktop-bridge.err"}
}
$env:BMW_ACTIVE_PEERS=$bridge.ports.psobject.Properties.Name -join ','
$nodeKeys=@{BMW_DESKTOP_MODE=$Mode;AUTH_PROXY_SECRET=$keys.Fidelity;RESERVATION_PROXY_SECRET=$keys.Reservation;MAINTENANCE_PROXY_SECRET=$keys.Maintenance;RABBIT_MONITOR_PASSWORD=$mq.RABBIT_MONITOR_PASSWORD}
foreach($entry in $bridge.ports.psobject.Properties){$nodeKeys['BRIDGE_'+$entry.Name]=$entry.Value}
$springKeys=@{BMW_DESKTOP_MODE=$Mode}
if($Mode -eq 'Tailscale'){
    $peers=Get-Content api_gateway/tailscale/peers.local.json -Raw|ConvertFrom-Json
    $nodeKeys.RECLAMATION_PROXY_SECRET=$keys.Reclamation
    foreach($name in 'fidelity','reservation','reclamation','maintenance'){
        if($peers.$name){
            $prefix='DRIVEHUB_PEERS_'+$name.ToUpperInvariant()
            $springKeys[$prefix+'_HOST']=$peers.$name.ip
            $springKeys[$prefix+'_SECRET']=$keys[$name]
        }
    }
}

if($SpringOnly){
    Invoke-BmwCompose up -d --pull never --force-recreate --no-deps spring
} else {
    Invoke-BmwCompose up -d --pull never --wait --wait-timeout 120 catalogue-db rabbit eureka front
    Invoke-BmwCompose up -d --pull never --force-recreate --no-deps users vehicle node spring
    Set-BmwRuntime users @{KEYCLOAK_ADMIN_CLIENT_SECRET=$client.Password}
    Set-BmwRuntime vehicle @{DB_PASSWORD=$db.Password;RABBIT_VEHICLE_CATALOGUE_PASSWORD=$mq.RABBIT_VEHICLE_CATALOGUE_PASSWORD}
    Set-BmwRuntime node $nodeKeys
}
Set-BmwRuntime spring $springKeys
Invoke-BmwCompose ps
foreach($port in 8082,8083,8761,18080,18090,3000){
    for($i=0;$i -lt 45;$i++){
        $url=switch($port){8083 {$catalogue} 8761 {$registry} 3000 {$front} default {"http://127.0.0.1:$port/health"}}
        if($null -ne (Read-BmwEndpoint $url)){break}
        Start-Sleep 2
    }
    if($i -eq 45){throw "Service non disponible sur $port"}
    Write-Host "OK $port"
}
foreach($route in 'api/v1/vehicles','v3/api-docs/user-management','v3/api-docs/vehicle-catalogue'){
    $uri="http://127.0.0.1:18090/$route"
    for($i=0;$i -lt 50;$i++){
        if($null -ne (Read-BmwEndpoint $uri)){break}
        Start-Sleep 2
    }
    if($i -eq 50){throw "Spring route not available: $route"}
    Write-Host "Spring OK $route"
}
if(!$SpringOnly -and $Mode -eq 'Tailscale'){& "$repo\start-https.ps1"}
