# Local development only. Read-only unless -Apply is supplied.
param(
    [switch]$Apply,
    [string]$CredentialPath = "$HOME\AppData\Local\BMWCatalogue\identity\kc-bootstrap.xml"
)
$ErrorActionPreference = 'Stop'
$kc = 'http://127.0.0.1:8081'
$aud = 'car-platform-maintenance-service'
try {
    $credential = Import-Clixml -LiteralPath $CredentialPath
    $token = Invoke-RestMethod "$kc/realms/master/protocol/openid-connect/token" -MaximumRedirection 0 -Method Post -Body @{
        grant_type = 'password'
        client_id = 'admin-cli'
        username = $credential.UserName
        password = $credential.GetNetworkCredential().Password
    }
    $headers = @{ Authorization = 'Bearer ' + $token.access_token }
    $clients = Invoke-RestMethod "$kc/admin/realms/car-platform/clients?clientId=car-platform-spa" -Headers $headers -MaximumRedirection 0
    $spa = @($clients | Where-Object clientId -eq 'car-platform-spa')
    if ($spa.Count -ne 1) { throw 'SPA client not unique' }
    $uri = "$kc/admin/realms/car-platform/clients/$($spa[0].id)/protocol-mappers/models"
    function Get-MaintenanceMapper {
        $all = Invoke-RestMethod $uri -Headers $headers -MaximumRedirection 0
        $all | Where-Object {
            $_.name -eq 'maintenance audience' -or
            $_.config.'included.custom.audience' -eq $aud -or
            $_.config.'included.client.audience' -eq $aud
        }
    }
    $found = @(Get-MaintenanceMapper)
    if (!$found.Count -and $Apply) {
        $mapper = @{
            name = 'maintenance audience'
            protocol = 'openid-connect'
            protocolMapper = 'oidc-audience-mapper'
            consentRequired = $false
            config = @{
                'included.custom.audience' = $aud
                'id.token.claim' = 'false'
                'access.token.claim' = 'true'
                'introspection.token.claim' = 'true'
            }
        }
        $null = Invoke-RestMethod $uri -Headers $headers -MaximumRedirection 0 -Method Post -ContentType 'application/json' -Body ($mapper | ConvertTo-Json -Depth 4)
        $found = @(Get-MaintenanceMapper)
    }
    if (!$found.Count) {
        Write-Output 'Maintenance mapper absent on car-platform-spa.'
    } elseif ($found.Count -eq 1 -and $found[0].protocolMapper -eq 'oidc-audience-mapper' -and
        $found[0].config.'access.token.claim' -eq 'true' -and
        $aud -in @($found[0].config.'included.custom.audience', $found[0].config.'included.client.audience')) {
        Write-Output 'Maintenance access-token mapper present on car-platform-spa.'
    } else {
        throw 'Conflicting mapper'
    }
} catch {
    throw 'Check local Keycloak, bootstrap credentials, SPA client and mapper conflicts. No existing mapper is overwritten.'
} finally {
    $credential = $null
    $token = $null
    $headers = $null
}
