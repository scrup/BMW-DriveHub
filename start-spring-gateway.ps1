param([switch]$Rebuild)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\bmw-common.ps1"
$module=Join-Path $repo 'platform\api-gateway'
$jar=Join-Path $module 'target\drivehub-gateway-0.0.1-SNAPSHOT.jar'
$url='http://127.0.0.1:18090/health'
if (Test-BmwTcp '127.0.0.1' 18090) {
    if ((Read-BmwEndpoint $url).service -ne 'drivehub-gateway') { throw 'Port 18090 deja utilise par un autre processus.' }
    if ($Rebuild) { throw 'Arreter uniquement la Gateway Spring avant de reconstruire le JAR.' }
    Write-Host 'Spring Gateway deja active sur 18090.'
    return
}
if (!(Read-BmwEndpoint $registry).applications) { throw 'Demarrer Eureka sur 8761 avant la Gateway Spring.' }
if (!(Read-BmwEndpoint $health).status) { Write-Warning 'Node 18080 indisponible. Les routes des collegues ne repondront pas.' }
if (!(Test-Path "$jdk\bin\java.exe")) {throw 'JDK 21 introuvable.'}
if ($Rebuild -or !(Test-Path $jar)) {
    $oldJava=$env:JAVA_HOME
    $oldPath=$env:Path
    try {
        $env:JAVA_HOME=$jdk
        $env:Path="$jdk\bin;$oldPath"
        & mvn.cmd -f "$module\pom.xml" -B -ntp package
        if ($LASTEXITCODE) {throw 'Echec de compilation ou de tests.'}
    } finally {
        $env:JAVA_HOME=$oldJava
        $env:Path=$oldPath
    }
}
$peerFile=Join-Path $gateway 'tailscale\peers.local.json'
if ((Test-Path $peerFile) -and (Get-BmwGatewayMode) -eq 'Tailscale') {
    $peers=Get-Content $peerFile -Raw | ConvertFrom-Json
    if ($peers.fidelity -and $peers.reservation -and $peers.reclamation) {
        & "$module\team.ps1"
        return
    }
}
$log=Join-Path $env:LOCALAPPDATA 'BMWDriveHub\logs'
New-Item -ItemType Directory -Force -Path $log | Out-Null
$process=Start-Process -FilePath "$jdk\bin\java.exe" -WorkingDirectory $module -WindowStyle Hidden -PassThru -ArgumentList '-jar target\drivehub-gateway-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1 --server.port=18090' -RedirectStandardOutput "$log\SpringGateway.log" -RedirectStandardError "$log\SpringGateway.err"
foreach ($i in 1..60) {
    Start-Sleep -Seconds 1
    if ($process.HasExited) {break}
    if ((Test-BmwTcp '127.0.0.1' 18090) -and (Read-BmwEndpoint $url).service -eq 'drivehub-gateway') {
        Write-Host "Spring Gateway : $url (PID $($process.Id))"
        return
    }
}
throw "Verifier $log\SpringGateway.log et SpringGateway.err."
