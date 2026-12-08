# syntax=docker/dockerfile:1
# Build context: the repository root (docker build -f sieve-hub-classifier-java/Dockerfile .), like the other services.
# The classifier depends on no shared library yet. Tests are skipped here and run with `mvn verify`.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY sieve-hub-classifier-java sieve-hub-classifier-java
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -f sieve-hub-classifier-java package -DskipTests \
    && cp sieve-hub-classifier-java/target/sieve-hub-classifier-*.jar /build/app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S sieve && adduser -S -G sieve sieve
WORKDIR /app
COPY --from=build /build/app.jar app.jar
USER sieve
# Configuration comes from environment variables only (the ../.env import is optional and absent here).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
# Structured (ECS JSON) logs, see src/main/resources/application-docker.yml.
ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
