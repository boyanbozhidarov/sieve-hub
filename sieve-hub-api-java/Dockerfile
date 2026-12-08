# syntax=docker/dockerfile:1
# Build context: the repository root (docker build -f sieve-hub-api-java/Dockerfile .).
# There is no aggregator pom, so the shared libraries are installed into the build stage's local repository first.
# Tests are skipped here: they need Docker (Testcontainers) and run with `mvn verify`.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY sieve-hub-contracts-java sieve-hub-contracts-java
COPY sieve-hub-client-isolation-java sieve-hub-client-isolation-java
COPY sieve-hub-api-java sieve-hub-api-java
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -f sieve-hub-contracts-java install -DskipTests \
    && mvn -B -q -f sieve-hub-client-isolation-java install -DskipTests \
    && mvn -B -q -f sieve-hub-api-java package -DskipTests \
    && cp sieve-hub-api-java/target/sieve-hub-api-*.jar /build/app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S sieve && adduser -S -G sieve sieve
WORKDIR /app
COPY --from=build /build/app.jar app.jar
USER sieve
EXPOSE 8080
# Heap follows the container memory limit; override through JAVA_TOOL_OPTIONS.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
# Structured (ECS JSON) logs, see src/main/resources/application-docker.yml.
ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
