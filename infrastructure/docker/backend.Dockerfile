# ============================================================
# Stage 1: Build with Maven & JDK 21
# ============================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /build

COPY backend/pom.xml ./pom.xml
RUN mvn -B dependency:go-offline

COPY backend/src ./src
RUN mvn -B -DskipTests clean package

# ============================================================
# Stage 2: Minimal Runtime Image (JRE 21 Alpine, non-root)
# ============================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S codeguard && adduser -S codeguard -G codeguard \
    && mkdir -p /app /tmp/codeguard-analysis \
    && chown -R codeguard:codeguard /app /tmp/codeguard-analysis

WORKDIR /app

COPY --from=builder --chown=codeguard:codeguard /build/target/*.jar app.jar

USER codeguard

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
    CMD wget -qO- "http://localhost:${PORT:-8080}/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
