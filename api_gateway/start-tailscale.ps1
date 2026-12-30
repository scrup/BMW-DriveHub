param(
  [ValidateSet('Check','Gateway','Share')][string]$Action='Check',
  [ValidateSet(18080,18081)][int]$Port=18081,
  [switch]$FidelityHealthOnly,
  [switch]$ReservationHealthOnly,
  [switch]$ReclamationProxy,
  [switch]$EventProxy
)
$ErrorActionPreference='Stop'
$Action=(Get-Culture).TextInfo.ToTitleCase($Action.ToLowerInvariant())
$child=$null
$info=[System.Diagnostics.ProcessStartInfo]::new()
$info.FileName=(Get-Command node.exe -CommandType Application | Select-Object -First 1).Source
$info.WorkingDirectory=$PSScriptRoot
$info.UseShellExecute=$false
$info.Arguments="tailscale/run.js $Action"
try {
  if ($Action -eq 'Gateway') {
    if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) { throw "Port $Port occupe. Aucun service arrete." }
    & $info.FileName "$PSScriptRoot\tailscale\run.js" Ready
    if ($LASTEXITCODE -ne 0) {
      throw 'Verifier Tailscale et le fichier peers.local.json.'
    }
    $info.EnvironmentVariables['PORT']="$Port"
    $peers=Get-Content "$PSScriptRoot\tailscale\peers.local.json" -Raw | ConvertFrom-Json
    $keys=[ordered]@{fidelity='AUTH_PROXY_SECRET';reservation='RESERVATION_PROXY_SECRET';maintenance='MAINTENANCE_PROXY_SECRET'}
    if ($ReclamationProxy) {
      if (!$peers.reclamation) {throw 'Configurer Reclamation avant le mode proxy.'}
      $keys.reclamation='RECLAMATION_PROXY_SECRET'
    } else { $info.EnvironmentVariables.Remove('RECLAMATION_PROXY_SECRET') }
    if ($EventProxy) {
      if (!$peers.event) { throw 'Configurer Event avant le mode proxy.' }
      $info.Arguments+=' --events'
      $keys.event='EVENT_PROXY_SECRET'
    }
    $info.EnvironmentVariables.Remove('BMW_FIDELITY_HEALTH_ONLY')
    $info.EnvironmentVariables.Remove('BMW_RESERVATION_HEALTH_ONLY')
    $used=@()
    foreach ($name in $keys.Keys) {
      $key=$keys[$name]
      if ($name -eq 'fidelity' -and $FidelityHealthOnly) {
        $info.EnvironmentVariables.Remove($key)
        $info.EnvironmentVariables['BMW_FIDELITY_HEALTH_ONLY']='1'
        continue
      }
      if ($name -eq 'reservation' -and $ReservationHealthOnly) {
        $info.EnvironmentVariables['BMW_RESERVATION_HEALTH_ONLY']='1'
        $info.EnvironmentVariables.Remove($key)
        continue
      }
      if (!$peers.$name) {
        $info.EnvironmentVariables[$key]=[guid]::NewGuid().ToString('N')
        continue
      }
      $value=$info.EnvironmentVariables[$key]
      if ([string]::IsNullOrWhiteSpace($value)) {
        $prompt = if ($name -eq 'fidelity') { 'Secret Fidelity (Entree pour supervision seule)' } else { "Secret $name" }
        $entry=Read-Host $prompt -AsSecureString
        try { $value=[Net.NetworkCredential]::new('', $entry).Password } finally { $entry.Dispose() }
      }
      if ($name -eq 'fidelity' -and [string]::IsNullOrWhiteSpace($value)) {
        $info.EnvironmentVariables.Remove($key)
        $info.EnvironmentVariables['BMW_FIDELITY_HEALTH_ONLY']='1'
        continue
      }
      if (!$value -or $value -cin $used -or ($name -in 'maintenance','event','reclamation' -and $value -notmatch '^[!-~]{32,}$')) { throw "Secret $name invalide ou reutilise." }
      $used+=$value
      $info.EnvironmentVariables[$key]=$value
    }
  }
  $child=[Diagnostics.Process]::Start($info)
  while (!$child.WaitForExit(500)) {}
  if ($child.ExitCode) { throw "Echec $Action. Verifier les messages ci-dessus." }
} finally {
  if ($child -and !$child.HasExited) { $child.Kill() }
  if ($child) { $child.Dispose() }
  $info.EnvironmentVariables.Clear()
}
