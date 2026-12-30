# List BMW accounts by default. Pass only IDs verified with the team members.
[CmdletBinding(SupportsShouldProcess)]
param([Guid[]]$UserId = @())
$ErrorActionPreference = 'Stop'
$kc = 'http://127.0.0.1:8081'
$base = "$kc/admin/realms/car-platform"
function Read-BmwRealm([string]$Path) {
    Invoke-RestMethod "$base/$Path" -Headers $headers -MaximumRedirection 0 -TimeoutSec 10
}
try {
    $credential = Import-Clixml -LiteralPath "$env:LOCALAPPDATA\BMWCatalogue\identity\kc-bootstrap.xml"
    $token = Invoke-RestMethod "$kc/realms/master/protocol/openid-connect/token" -Method Post -MaximumRedirection 0 -TimeoutSec 10 -Body @{
        grant_type='password'
        client_id='admin-cli'
        username=$credential.UserName
        password=$credential.GetNetworkCredential().Password
    }
    $headers = @{Authorization='Bearer '+$token.access_token}
    $role = Read-BmwRealm 'roles/ADMIN'
    if ($role.name -cne 'ADMIN' -or !$role.id -or $role.clientRole -or $role.composite) {
        throw 'Expected the non-composite ADMIN realm role.'
    }
    $apply = $UserId.Count -gt 0
    if ($apply) {
        $accounts = foreach ($id in $UserId) {
            $account = Read-BmwRealm "users/$id"
            if ($account.id -ne $id.ToString() -or !$account.enabled -or $account.serviceAccountClientId) {
                throw 'Select an active personal account.'
            }
            $account
        }
    } else {
        $accounts = Read-BmwRealm 'users?max=1000'
    }
    foreach ($user in $accounts) {
        $path = "users/$($user.id)/role-mappings/realm"
        $roles = Read-BmwRealm "$path/composite"
        $admin = $role.id -in $roles.id
        if ($apply -and !$admin -and $PSCmdlet.ShouldProcess("$($user.username) ($($user.id))",'Grant BMW ADMIN')) {
            $body = ConvertTo-Json -InputObject @(@{id=$role.id;name=$role.name}) -Compress
            $null = Invoke-RestMethod "$base/$path" -Method Post -MaximumRedirection 0 -TimeoutSec 10 -Headers $headers -ContentType application/json -Body $body
            $roles = Read-BmwRealm "$path/composite"
            $admin = $role.id -in $roles.id
            if (!$admin) {throw 'Role verification failed.'}
        }
        [pscustomobject]@{Username=$user.username;Enabled=$user.enabled;Admin=$admin;UserId=$user.id}
    }
} finally {
    $credential=$null
    $token=$null
    $headers=$null
}
