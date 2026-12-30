# Eureka Server

The Spring Boot Eureka registry listens on port `8761`. Vehicle and Maintenance use it for registration and discovery; Maintenance calls Vehicle by the Eureka service ID `vehicle-catalogue-service` through OpenFeign.

From the repository root, start the registry with Java 21 and the available Maven Wrapper:

```powershell
.\services\vehicle-service\mvnw.cmd -f infra\eureka-server\pom.xml spring-boot:run
```

Open `http://localhost:8761` to confirm that the registry is available. The standalone Eureka server does not register itself or fetch another registry.
