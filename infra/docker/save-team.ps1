$ErrorActionPreference='Stop'
$target="$env:LOCALAPPDATA\BMWCatalogue\identity\desktop-peers.xml"
$keys=@{}
$seen=@()
foreach($name in 'Fidelity','Reservation','Maintenance','Reclamation'){
  do{
    $v=Read-Host "Secret $name (valeur seule)" -AsSecureString
    $plain=[Net.NetworkCredential]::new('', $v).Password
    $ok=$plain -cmatch '^[!-~]{32,}$' -and $plain -cnotin $seen
    if(!$ok){Write-Warning 'Secret trop court, espace ou doublon. Recommence.'}
  }until($ok)
  $seen+=$plain
  $keys[$name]=$v
}
$keys|Export-Clixml -LiteralPath $target
Write-Host 'Secrets enregistres avec le chiffrement Windows.'
