# Multi-stage Dockerfile for Yubi Voice Auditor
# All base images pinned by tag for reproducibility

# Build stage - Maven 3.9.6 with Eclipse Temurin 21
FROM maven:3.9.6-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Copy Maven wrapper and pom.xml first for dependency caching
COPY .mvn/ .mvn/
COPY mvnw mvnw.cmd pom.xml ./

# Download dependencies (offline-capable after first run)
RUN ./mvnw dependency:go-offline -B

# Copy source code
COPY src/ src/

# Build the application
RUN ./mvnw clean package -DskipTests -B

# Run tests
RUN ./mvnw test -B

# Runtime stage - Eclipse Temurin 21 JRE Alpine
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Create non-root user
RUN addgroup -g 1000 -S appgroup && \
    adduser -u 1000 -S appuser -G appgroup

# Copy built JAR from builder
COPY --from=builder /app/target/yubi-voice-auditor-1.0.0-SNAPSHOT.jar app.jar

# Copy sample data and policies
COPY --from=builder /app/src/main/resources/samples/ ./samples/
COPY --from=builder /app/src/main/resources/policies.yml ./policies.yml

# Change ownership
RUN chown -R appuser:appgroup /app

USER appuser

# JVM options for containerized environment
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseContainerSupport -Djava.security.egd=file:/dev/./urandom"

# Entry point
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]