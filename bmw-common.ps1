# Shared read-only probes. Never print command lines, tokens or response bodies.
$repo = $PSScriptRoot
$gateway = Join-Path $repo 'api_gateway'
$wifi = Join-Path (Split-Path $repo) 'BMW-WiFi'
$kc = Join-Path $env:USERPROFILE 'keycloak-26.8.4'
$jdk = Join-Path (Split-Path $repo) '2026-12-20\project-bmw-vehicle-catalogue-microservice-act\work\jdk-21.0.13.1+2'
if (!(Test-Path "$jdk\bin\java.exe") -and $env:JAVA_HOME) { $jdk=$env:JAVA_HOME }
$registry='http://127.0.0.1:8761/eureka/apps'
$catalogue='http://127.0.0.1:8083/api/v1/vehicles'
$auth='http://127.0.0.1:8081/realms/car-platform/.well-known/openid-configuration'
$health='http://127.0.0.1:18080/health'
$front='http://127.0.0.1:3000/'
function Read-BmwEndpoint($Url) {
    try {
        $accept=if ($Url -eq $front) {'text/html'} else {'application/json'}
        Invoke-RestMethod -Uri $Url -Headers @{Accept=$accept} -TimeoutSec 4 -MaximumRedirection 0 -ErrorAction Stop
    } catch { return $null }
}
function Test-BmwTcp($Address,$Port) {
    $client=New-Object Net.Sockets.TcpClient
    try {
        $task=$client.ConnectAsync([string]$Address,[int]$Port)
        return ($task.Wait(1500) -and $client.Connected)
    } catch { return $false } finally { $client.Dispose() }
}
function Get-BmwGatewayMode {
    $owner=Get-NetTCPConnection -State Listen -LocalPort 18080 -LocalAddress 127.0.0.1 -ErrorAction SilentlyContinue
    if (!$owner) { return 'Absent' }
    $proc=Get-CimInstance Win32_Process -Filter "ProcessId=$($owner.OwningProcess)"
    if ($proc.Name -eq 'node.exe' -and $proc.CommandLine -match 'tailscale[\\/]run\.js"?\s+Gateway') {return 'Tailscale'}
    if ($proc.Name -eq 'node.exe' -and $proc.CommandLine -match 'src[\\/]server\.js') {
        $parent=Get-CimInstance Win32_Process -Filter "ProcessId=$($proc.ParentProcessId)"
        if ($parent.CommandLine -match 'start-maintenance-wifi\.ps1') {return 'WiFi'}
    }
    return 'Inconnu'
}
function Get-BmwAddress($Mode) {
    if ($Mode -eq 'WiFi') {
        $net=Get-NetConnectionProfile -InterfaceAlias WiFi -ErrorAction SilentlyContinue
        $ip=Get-NetIPAddress -InterfaceAlias WiFi -AddressFamily IPv4 -AddressState Preferred -ErrorAction SilentlyContinue
        if ($net.Name -eq 'Garfield 2' -and $ip.IPAddress -contains '192.168.0.152') {return '192.168.0.152'}
    } else {
        $cli="$env:ProgramFiles\Tailscale\tailscale.exe"
        if (Test-Path $cli) {
            $state= & $cli status --json 2>$null | ConvertFrom-Json
            if ($state.BackendState -eq 'Running') {
                $ip=Get-NetIPAddress -InterfaceAlias Tailscale -AddressFamily IPv4 -ErrorAction SilentlyContinue
                return ($state.Self.TailscaleIPs | Where-Object {$_ -in $ip.IPAddress} | Select-Object -First 1)
            }
        }
    }
}
function Test-BmwRegistration($Address) {
    $app=(Read-BmwEndpoint "$registry/VEHICLE-CATALOGUE-SERVICE").application
    return [bool]($app.instance | Where-Object { $_.status -eq 'UP' -and $_.hostName -eq $Address -and $_.port.'$' -eq 8083 })
}
