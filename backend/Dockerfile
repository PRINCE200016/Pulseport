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

# Allow JAVA_TOOL_OPTIONS to be passed from Render env vars
# e.g. JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75.0 -Xss512k
ENV JAVA_TOOL_OPTIONS=""

WORKDIR /app

# Non-root user for security
RUN addgroup -S pulseport && adduser -S -G pulseport pulseport

COPY --from=builder /app/target/*.jar app.jar

RUN chown pulseport:pulseport app.jar

USER pulseport

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
