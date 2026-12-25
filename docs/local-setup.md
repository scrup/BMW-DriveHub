# Local Setup

The repository currently contains the architecture scaffold and component placeholders; runnable application and infrastructure definitions are not yet present.

## Prepare local configuration

1. Copy `.env.example` to `.env` when local variables are added.
2. Keep credentials and other secrets in the local `.env`; do not commit them.
3. Follow the component README for prerequisites and commands once that component has an implementation.

Docker and Compose definitions are expected under `infra/docker/`. This guide will be updated with verified startup, health-check, and teardown commands when that environment is added.
