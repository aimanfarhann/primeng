# Multi-stage build for the Spring Boot API.
# Stage 1: build the executable jar with Maven (deps cached in their own layer).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src/ src/
RUN mvn -q -B -DskipTests package

# Stage 2: slim runtime image with just the JRE and the jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# Flyway migrates and the idempotent seeders populate a buyable catalog on first boot.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
