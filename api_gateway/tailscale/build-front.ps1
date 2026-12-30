$ErrorActionPreference='Stop'
$domain=(& tailscale status --json | ConvertFrom-Json).Self.DNSName.TrimEnd('.')
if ($domain -notmatch '^[a-z0-9-]+\.[a-z0-9-]+\.ts\.net$') {throw 'Verifier MagicDNS'}
Push-Location "$PSScriptRoot\..\..\front"
try {
  $env:VITE_API_GATEWAY_URL="https://$domain"
  $env:VITE_KEYCLOAK_URL="https://${domain}:8443"
  $env:VITE_USE_PREVIEW_DATA='false'
  $env:VITE_KEYCLOAK_CLIENT_ID='car-platform-spa'
  $env:VITE_KEYCLOAK_REALM='car-platform'
  & .\node_modules\.bin\vite.cmd build --outDir dist-private
  if ($LASTEXITCODE) {throw 'Build failed'}
} finally {Pop-Location}
