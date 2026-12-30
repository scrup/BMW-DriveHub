$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot\..\.."
try {
    $env:VITE_API_GATEWAY_URL='http://localhost:18080'
    $env:VITE_KEYCLOAK_URL='http://localhost:8081'
    $env:VITE_KEYCLOAK_REALM='car-platform'
    $env:VITE_KEYCLOAK_CLIENT_ID='car-platform-spa'
    $env:VITE_USE_PREVIEW_DATA='false'
    Push-Location front
    try {
        & .\node_modules\.bin\vite.cmd build --outDir dist-desktop
        if($LASTEXITCODE){throw 'Build failed'}
    } finally { Pop-Location }
    & .\api_gateway\tailscale\build-front.ps1
} finally { Pop-Location }
