# ---- Build Stage ----
FROM maven:3.9-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Cache dependencies first (layer optimization)
COPY pom.xml .
COPY .mvn .mvn
RUN mvn dependency:go-offline -B -q

# Build application
COPY src src
RUN mvn clean package -DskipTests -B -q

# ---- Run Stage ----
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S authgroup && adduser -S authuser -G authgroup

WORKDIR /app

# Add non-root user
USER authuser

# JVM tuning flags
ENV JAVA_OPTS="-XX:+UseZGC \
    -XX:MaxGCPauseMillis=50 \
    -XX:+ZGenerational \
    -XX:ConcGCThreads=2 \
    -XX:ParallelGCThreads=4 \
    -XX:+HeapDumpOnOutOfMemoryError \
    -XX:HeapDumpPath=/tmp/heapdump.hprof \
    -Xms256m -Xmx512m \
    -Djava.security.egd=file:/dev/./urandom"

COPY --from=builder /app/target/*.jar app.jar

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1

EXPOSE 8080 5005

ENTRYPOINT ["sh", "-c", "java ${JAVA_OPTS} -agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005 -jar app.jar"]