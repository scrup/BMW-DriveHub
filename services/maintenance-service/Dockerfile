FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY services/maintenance-service/pom.xml ./pom.xml
COPY services/maintenance-service/src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build /workspace/target/maintenance-service-*.jar /app/maintenance-service.jar
USER 10001:10001
ENV SERVER_ADDRESS=0.0.0.0 SERVER_PORT=8084 SPRING_PROFILES_ACTIVE=docker
EXPOSE 8084
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl --fail --silent http://127.0.0.1:8084/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/maintenance-service.jar"]
