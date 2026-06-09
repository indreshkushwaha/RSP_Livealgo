# =============================================================
# Backend Dockerfile — Production Multi-Stage Build
# =============================================================
# Stage 1 (deps):    Download Maven dependencies (cached layer)
# Stage 2 (builder): Compile + package the fat JAR
# Stage 3 (runtime): Minimal JRE — only the JAR runs here
#
# Why three stages instead of two?
#   Separating dependency download from compilation means:
#   - If only src/ changes → Stage 1 cache is reused (fast)
#   - If pom.xml changes   → Stage 1 re-downloads (correct)
# =============================================================

# ── Stage 1: Dependency cache ────────────────────────────────
FROM eclipse-temurin:21-jdk-alpine AS deps

# Install Maven (Alpine package — small, consistent version)
RUN apk add --no-cache maven

WORKDIR /build

# Copy ONLY the files needed to resolve dependencies.
# This layer is cached until pom.xml or maven-wrapper.properties changes.
COPY pom.xml .
COPY .mvn/ .mvn/

# Download all runtime + test dependencies into the local Maven cache.
# -B: batch mode (no interactive prompts)
# dependency:go-offline: downloads everything that could be needed
RUN mvn dependency:go-offline -B --no-transfer-progress

# ── Stage 2: Build ────────────────────────────────────────────
FROM deps AS builder

# Copy application source — this layer invalidates on any src/ change
COPY src ./src

# Package the fat JAR, skip tests (tests run separately in CI via Testcontainers)
RUN mvn clean package -DskipTests -B --no-transfer-progress

# ── Stage 3: Runtime ──────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Install curl for Docker HEALTHCHECK (curl is not in jre-alpine by default)
RUN apk add --no-cache curl

# Security: run as non-root user
# addgroup -S = system group, adduser -S = system user, no password, no home dir
RUN addgroup -S trading && adduser -S trading -G trading \
    && mkdir -p /var/log/trading \
    && chown trading:trading /var/log/trading

WORKDIR /app

# Copy only the packaged JAR from the builder stage — nothing else
COPY --from=builder /build/target/*.jar app.jar

# ── JVM Container Flags ────────────────────────────────────────
# UseContainerSupport:    JVM reads cgroup memory/CPU limits (Java 11+, on by default in 21)
# MaxRAMPercentage=75.0:  Cap heap at 75% of container RAM (leaves room for metaspace, etc.)
# ExitOnOutOfMemoryError: Fail fast — let the orchestrator restart rather than limp along
# security.egd:           /dev/./urandom avoids blocking on entropy (safe for non-crypto use)
ENV LOG_PATH=/var/log/trading \
    JAVA_OPTS="\
  -XX:+UseContainerSupport \
  -XX:MaxRAMPercentage=75.0 \
  -XX:+ExitOnOutOfMemoryError \
  -Djava.security.egd=file:/dev/./urandom \
  -Dspring.profiles.active=default"

EXPOSE 8080

# HEALTHCHECK runs inside the container.
# --start-period=60s: grace period while Spring Boot starts up
# curl hits the Spring Boot Actuator health endpoint
HEALTHCHECK \
  --interval=30s \
  --timeout=10s \
  --start-period=60s \
  --retries=3 \
  CMD curl -f http://localhost:8080/api/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
