# Only this service and its Maven child receive the local service-account secret.
$ErrorActionPreference = 'Stop'
$path = Join-Path $env:LOCALAPPDATA 'BMWCatalogue\identity\user-management.xml'
$oldJava = $env:JAVA_HOME
$oldPath = $env:Path
$previous = $env:KEYCLOAK_ADMIN_CLIENT_SECRET
Push-Location $PSScriptRoot
try {
    $common = Join-Path $PSScriptRoot '..\..\bmw-common.ps1'
    if (Test-Path $common) {
        . $common
        if (Test-Path "$jdk\bin\java.exe") {
            $env:JAVA_HOME = $jdk
            $env:Path = "$jdk\bin;$oldPath"
        }
    }
    if ([string]::IsNullOrWhiteSpace($previous) -and (Test-Path -LiteralPath $path)) {
        $client = Import-Clixml -LiteralPath $path
        if ($client.UserName -ne 'car-platform-user-management') { throw 'Compte de service inattendu.' }
        $env:KEYCLOAK_ADMIN_CLIENT_SECRET = $client.GetNetworkCredential().Password
        # Never send the local credential to a remote server configured elsewhere.
        $env:KEYCLOAK_BASE_URL = 'http://127.0.0.1:8081'
        $env:KEYCLOAK_ADMIN_REALM = 'car-platform'
        $env:KEYCLOAK_ADMIN_CLIENT_ID = $client.UserName
    }
    & mvn.cmd -B -ntp spring-boot:run '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8082'
    if ($LASTEXITCODE) {throw 'User Management failed.'}
} finally {
    $env:KEYCLOAK_ADMIN_CLIENT_SECRET = $previous
    $env:JAVA_HOME = $oldJava
    $env:Path = $oldPath
    Pop-Location
}
