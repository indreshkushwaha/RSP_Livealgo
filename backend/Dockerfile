# =============================================================
# Backend Dockerfile
# Multi-stage build: builder → runtime
# =============================================================
# Stage 1 (builder):  Maven + JDK 21 → compile & package
# Stage 2 (runtime):  JRE 21 slim    → minimal final image
# =============================================================

# ── Stage 1: Build ──────────────────────────────────────────
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /build

# Cache Maven dependencies first (layer caching optimisation)
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -B 2>/dev/null || true

# Copy source and build
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -B

# ── Stage 2: Runtime ────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Non-root user for security
RUN addgroup -S trading && adduser -S trading -G trading
USER trading

WORKDIR /app

# Copy the fat jar from builder
COPY --from=builder /build/target/*.jar app.jar

# JVM tuning for containers:
#   -XX:+UseContainerSupport       honours cgroup memory limits
#   -XX:MaxRAMPercentage=75.0      use 75% of container RAM for heap
#   -Djava.security.egd            faster SecureRandom on Linux
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
