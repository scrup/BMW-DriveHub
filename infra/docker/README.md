# Maintenance Docker profile

The compose setup for Maintenance is in `maintenance-compose.yml`. Copy `.env.example` to `.env` and use local-only, URL-safe database credentials; do not commit `.env`.

From the repository root:

```powershell
Copy-Item infra/docker/.env.example infra/docker/.env
docker compose --env-file infra/docker/.env -f infra/docker/maintenance-compose.yml up --build
```

The Compose file starts MongoDB and the Maintenance service with Spring profile `docker`. MongoDB and HTTP `8084` are both bound to `127.0.0.1` on the host. MongoDB is not reachable through Wi-Fi or Tailscale. This profile uses the host Vehicle Catalogue URL and disables Eureka registration; it is a local development profile, separate from `tailscale`.

Docker was not installed on the audit machine, so these files were statically reviewed but the image and compose runtime were not executed.
