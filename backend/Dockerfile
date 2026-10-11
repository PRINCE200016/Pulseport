# ─────────────────────────────────────────────────────────────
# Stage 1: Build
# ─────────────────────────────────────────────────────────────
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Cache dependency resolution layer
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Build the fat JAR
COPY src ./src
RUN mvn package -DskipTests -q

# ─────────────────────────────────────────────────────────────
# Stage 2: Runtime (JRE 21, minimal footprint)
# ─────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine

# The image runs the prod profile unless told otherwise (docker-compose sets dev). Without this, a
# missing SPRING_PROFILES_ACTIVE would fall back to dev and its local-only defaults.
ENV SPRING_PROFILES_ACTIVE=prod

# Sized for a 512 MB free instance; override with the JAVA_TOOL_OPTIONS env var on the host
# ExitOnOutOfMemoryError: a JVM out of memory is unreliable; exit so Render restarts it cleanly
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"

WORKDIR /app

# Non-root user for security
RUN addgroup -S pulseport && adduser -S -G pulseport pulseport

COPY --from=builder --chown=pulseport:pulseport /app/target/*.jar app.jar

USER pulseport

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
