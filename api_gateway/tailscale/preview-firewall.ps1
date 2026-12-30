# Preview only. Never creates firewall rules.
$ErrorActionPreference='Stop'
$peers=Get-Content "$PSScriptRoot\peers.local.json" -Raw | ConvertFrom-Json
$local=(& "$env:ProgramFiles\Tailscale\tailscale.exe" ip -4 | Select-Object -First 1)
function Test-PrivateTailAddress([string]$Address) {
  $ip=$null
  return [Net.IPAddress]::TryParse($Address,[ref]$ip) -and $ip.ToString() -ceq $Address -and
    $Address -match '^100\.(6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7])\.\d+\.\d+$' -and $Address -ne '100.100.100.100'
}
if (!(Test-PrivateTailAddress $local)) { throw 'Connecter Tailscale.' }
foreach ($port in 8761,8083) {
  $addresses=@(foreach ($name in 'fidelity','reservation','maintenance','event','reclamation') {
    $peer=$peers.$name
    if ($peer -and $port -in $peer.share) {
      if (!(Test-PrivateTailAddress $peer.ip) -or $peer.ip -eq $local) { throw "Adresse incorrecte pour $name" }
      $peer.ip
    }
  })
  $file=Join-Path $PSScriptRoot 'catalogue.local.json'
  if ($port -eq 8083 -and (Test-Path -LiteralPath $file)) {
    foreach ($ip in (Get-Content -LiteralPath $file -Raw | ConvertFrom-Json)) {
      if (!(Test-PrivateTailAddress $ip) -or $ip -eq $local) {throw 'Adresse catalogue incorrecte'}
      if ($ip -notin $addresses) {$addresses += $ip}
    }
  }
  if ($addresses.Count) {
    [PSCustomObject]@{Direction='Inbound';Interface='Tailscale';LocalAddress=$local;Protocol='TCP';LocalPort=$port;RemoteAddress=($addresses -join ',')}
  } else { Write-Output "Port $port : aucun acces prevu" }
}
