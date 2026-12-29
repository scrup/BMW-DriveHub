param([ValidateSet('WiFi','Tailscale')][string]$Mode)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\bmw-common.ps1"
$actual=Get-BmwGatewayMode
if (!$Mode -and $actual -in 'WiFi','Tailscale') { $Mode=$actual }
function Show-BmwCheck($Name,$Result,$Success='OK',$Failure='INDISPONIBLE') {
    $status=if ($Result) {$Success} else {$Failure}
    '{0,-30} {1}' -f $Name,$status
}
"BMW DriveHub | Gateway : $actual"
Show-BmwCheck 'Keycloak (8081)' ([bool](Read-BmwEndpoint $auth).issuer)
$users=(Read-BmwEndpoint 'http://127.0.0.1:8082/health').status
if ($users -eq 'NOT_CONFIGURED') { 'User Management (8082)         ACTIF - COMPTE DE SERVICE NON CONFIGURE' }
else { Show-BmwCheck 'User Management (8082)' ($users -eq 'ok') 'PROCESSUS OK' }
$directory=(Read-BmwEndpoint "$registry/USER-MANAGEMENT-SERVICE").application.instance
Show-BmwCheck 'Annonce Users dans Eureka' ([bool]($directory | Where-Object { $_.status -eq 'UP' -and $_.hostName -eq '127.0.0.1' })) 'UP' 'ABSENTE OU IP INCORRECTE'
Show-BmwCheck 'Eureka (8761)' ($null -ne (Read-BmwEndpoint $registry).applications)
$pg="$env:LOCALAPPDATA\BMWCatalogue\pgsql\bin\pg_isready.exe"
if (Test-Path $pg) {
    & $pg -h 127.0.0.1 -p 55432 -U bmw_catalogue_app -d bmw_catalogue_db -t 2 -q
    Show-BmwCheck 'PostgreSQL (55432)' ($LASTEXITCODE -eq 0)
} else { Show-BmwCheck 'PostgreSQL (55432)' (Test-BmwTcp 127.0.0.1 55432) 'TCP OK' }
$vehicles=Read-BmwEndpoint $catalogue
Show-BmwCheck 'Vehicle (8083)' ($null -ne $vehicles.total) "OK - $($vehicles.total) vehicules"
Show-BmwCheck 'Gateway (18080)' ((Read-BmwEndpoint $health).status -eq 'ok')
if (Test-BmwTcp '127.0.0.1' 18090) {
    Show-BmwCheck 'Spring Gateway (18090)' ((Read-BmwEndpoint 'http://127.0.0.1:18090/health').service -eq 'drivehub-gateway')
    Show-BmwCheck 'Users via Spring / Eureka' ((Read-BmwEndpoint 'http://127.0.0.1:18090/health/user-management').status -eq 'ok')
    $springVehicles=Read-BmwEndpoint 'http://127.0.0.1:18090/api/v1/vehicles'
    Show-BmwCheck 'Vehicle via Spring / Eureka' ($null -ne $springVehicles.total) "OK - $($springVehicles.total) vehicules"
}
$via=Read-BmwEndpoint 'http://127.0.0.1:18080/api/v1/vehicles'
Show-BmwCheck 'Vehicle via Gateway' ($null -ne $via.total) "OK - $($via.total) vehicules"
Show-BmwCheck 'Frontend (3000)' ((Read-BmwEndpoint $front) -match 'id="root"')
if (!$Mode) { 'Mode non detecte. Preciser -Mode WiFi ou -Mode Tailscale.'; return }
$address=Get-BmwAddress $Mode
if (!$address) { "Reseau $Mode indisponible ou non autorise. Aucun test distant."; return }
"Reseau : $Mode ($address)"
if ($actual -ne $Mode) { 'Attention : la Gateway active ne confirme pas ce mode.' }
Show-BmwCheck 'Annonce Vehicle dans Eureka' (Test-BmwRegistration $address) 'UP' 'ABSENTE OU IP INCORRECTE'
Show-BmwCheck 'Partage Eureka' ($null -ne (Read-BmwEndpoint "http://$($address):8761/eureka/apps").applications)
Show-BmwCheck 'Partage Vehicle' ($null -ne (Read-BmwEndpoint "http://$($address):8083/api/v1/vehicles").total)
'Pairs distants (TCP uniquement, sans authentification)'
if ($Mode -eq 'Tailscale') {
    & node "$gateway\tailscale\run.js" Check
} else {
    $targets=[ordered]@{Fidelity='161:3006';Reservation='162:3001';Maintenance='151:8084';Event='188:18084'}
    foreach ($name in $targets.Keys) {
        $suffix,$port=$targets[$name].Split(':')
        $ip="192.168.0.$suffix"
        $route=Find-NetRoute -RemoteIPAddress $ip | Where-Object IPAddress -eq $address
        if ($route.InterfaceAlias -eq 'WiFi') { Show-BmwCheck "$name ($port)" (Test-BmwTcp $ip $port) 'TCP OK' }
        else { "$name - route WiFi absente" }
    }
}
