# ─────────────────────────────────────────────────────────────
# Stage 1: Build
# ─────────────────────────────────────────────────────────────
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Cache dependency resolution layer
COPY maven-settings-docker.xml /root/.m2/settings.xml
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Build the fat JAR, then unpack it: CDS needs the exploded layout (app.jar + lib/)
COPY src ./src
RUN mvn package -DskipTests -q \
 && cp target/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --destination extracted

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

COPY --from=builder --chown=pulseport:pulseport /app/extracted/ ./

# Class Data Sharing: the 0.1 CPU instance spends most of its startup loading classes, too slow for
# Render's port scan. A training run refreshes the context once (no database: Flyway off, Hibernate
# told not to read JDBC metadata) and saves the loaded classes to app.jsa for every later start.
# The values below exist only for this build step; they are not baked into the image.
RUN JWT_SECRET=Y2RzLXRyYWluaW5nLW9ubHktbm90LWEtcmVhbC1zZWNyZXQtMzJieXRlcw== \
    OTP_SECRET=Y2RzLXRyYWluaW5nLW9ubHktbm90LWEtcmVhbC1zZWNyZXQtMzJieXRlcw== \
    CRON_SECRET=cds-training-only DATABASE_USERNAME=cds DATABASE_PASSWORD=cds \
    DATABASE_URL=jdbc:postgresql://localhost:5432/cds \
    BREVO_API_KEY=cds-training-only MAIL_FROM=cds@example.com \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
         -Dspring.flyway.enabled=false \
         -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
         -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
         -jar app.jar

USER pulseport

EXPOSE 8080

ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-jar", "app.jar"]
