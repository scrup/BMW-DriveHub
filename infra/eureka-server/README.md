# Eureka Server

Standalone Spring Cloud Netflix registry for local development. Requires Java 21.

## Run from the repository root

In PowerShell, start the registry first and leave the terminal open.

```powershell
Set-Location .\infra\eureka-server
.\mvnw.cmd spring-boot:run
```

Open [the dashboard](http://localhost:8761/). The registry API lives under
`/eureka/`. The server does not register itself or fetch a peer registry.

In another terminal, start the catalogue with its configured PostgreSQL database.
On Windows with the local BMWCatalogue installation, run from the repository root:

```powershell
Set-Location .\services\vehicle-service
.\catalogue.ps1 run
```

## Verify discovery

Allow a few seconds for registration and the registry cache to refresh.
Run in a third PowerShell window:

```powershell
$url = 'http://localhost:8761/eureka/apps/VEHICLE-CATALOGUE-SERVICE'
$result = Invoke-RestMethod -Uri $url -Headers @{ Accept = 'application/json' }
$result.application.instance | Select-Object app, status, hostName, @{Name='port'; Expression={$_.port.'$'}}
```

Expect `VEHICLE-CATALOGUE-SERVICE`, `UP`, `localhost` and port `8083`.
The registry is in memory. Start it again after a reboot. Clients register
automatically and renew their leases.

## Configuration

The server defaults to `SERVER_ADDRESS=127.0.0.1` and `SERVER_PORT=8761`.
Keep this unauthenticated development registry on a private interface.
If the registry address changes, set the catalogue's `EUREKA_SERVER_URL`
to its reachable URL including the trailing `/eureka/`.
