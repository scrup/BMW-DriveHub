# BMW DriveHub

A microservices platform with an Angular frontend, Rust services, and supporting infrastructure.

## Repository structure

- `frontend-angular/` — Angular application; owned by frontend developer(s).
- `fidelity-service/` — Rust + Axum service; your responsibility.
- `recommendation-service/` — Rust + Axum service; your responsibility.
- `other-microservices/` — Services owned by other team members.
- `infrastructure/` — Docker Compose, gateway, Keycloak, RabbitMQ, and Eureka.

Each directory currently contains a README placeholder. Add each component's implementation and setup instructions there as it is developed.
