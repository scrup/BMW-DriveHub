param([switch]$Trial,[switch]$Direct,[switch]$Replace)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\..\..\bmw-common.ps1"
$port=if($Trial){18091}else{18090}
$jar=if($Trial){'target\candidate\target\drivehub-gateway-0.0.1-SNAPSHOT.jar'}else{'target\drivehub-gateway-0.0.1-SNAPSHOT.jar'}
if (!(Test-Path "$PSScriptRoot\$jar")) {throw 'Build the Spring Gateway first.'}
$peers=Get-Content "$gateway\tailscale\peers.local.json" -Raw | ConvertFrom-Json
$state=(& tailscale status --json | ConvertFrom-Json)
$launch=@('-jar',$jar,'--server.address=127.0.0.1',"--server.port=$port")
if($Trial){$launch+='--eureka.client.register-with-eureka=false'}
$start=[Diagnostics.ProcessStartInfo]::new()
$start.FileName="$jdk\bin\java.exe"
$start.WorkingDirectory=$PSScriptRoot
$start.UseShellExecute=$false
$start.CreateNoWindow=$true
$names='fidelity','reservation','reclamation'
if($peers.maintenance){$names+='maintenance'}
$seen=@()
try {
    foreach($name in $names){
        $ip=$peers.$name.ip
        $peer=@($state.Peer.PSObject.Properties.Value | Where-Object {$_.TailscaleIPs -contains $ip})
        if($peer.Count -ne 1 -or $ip -notmatch '^100\.\d+\.\d+\.\d+$'){throw "Verifier le pair $name"}
        $launch+="--drivehub.peers.$name.host=$ip"
        $key="DRIVEHUB_PEERS_$($name.ToUpperInvariant())_SECRET"
        $start.EnvironmentVariables.Remove($key)
        if($Direct){
            $entry=Read-Host "Secret $name ($($peer[0].HostName) / $ip)" -AsSecureString
            try {$value=[Net.NetworkCredential]::new('', $entry).Password} finally {$entry.Dispose()}
            if($value -notmatch '^[!-~]+$' -or $value -cin $seen){throw 'Secret vide, invalide ou reutilise. Aucun remplacement.'}
            $seen+=$value
            $start.EnvironmentVariables[$key]=$value
        }
    }
    $start.Arguments=$launch -join ' '
    $listener=Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if($listener){
        $process=Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
        if($Trial -or !$Replace -or $process.Name -ne 'java.exe' -or $process.CommandLine -notmatch 'drivehub-gateway-0.0.1-SNAPSHOT.jar' -or (Invoke-RestMethod "http://127.0.0.1:$port/health" -TimeoutSec 4).service -ne 'drivehub-gateway'){throw 'Port occupe, aucun remplacement.'}
        Stop-Process -Id $process.ProcessId
        Start-Sleep -Seconds 1
    }
    $child=[Diagnostics.Process]::Start($start)
} finally { $start.EnvironmentVariables.Clear();$seen=$null;$value=$null }
Write-Host "PID $($child.Id)"
foreach($i in 1..60){
    Start-Sleep -Seconds 1
    if($child.HasExited){throw 'Echec du demarrage Spring'}
    try{if((Invoke-RestMethod "http://127.0.0.1:$port/health" -TimeoutSec 2).service -eq 'drivehub-gateway'){Write-Host "Spring OK $port";return}}catch{}
}
throw 'Verifier le demarrage Spring'
