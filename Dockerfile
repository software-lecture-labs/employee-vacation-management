# syntax=docker/dockerfile:1
# Uygulama imajı: çok aşamalı derleme (DEPLOYMENT.md, "Docker").
#   docker build -t evm-app .
# Çalıştırmak için docker-compose.yml kullanılır (ortam değişkenleri .env'den gelir).

# --- 1) Derleme: Maven + Temurin 21 ---------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src/ src/
# Testler CI'da ve geliştiricinin bilgisayarında koşar; imaj derlemesi Docker içinde Docker
# (Testcontainers) gerektirmesin diye burada atlanır.
RUN --mount=type=cache,target=/root/.m2 \
    mvn --batch-mode --no-transfer-progress -DskipTests package

# --- 2) Çalıştırma: sadece JRE, root olmayan kullanıcı ---------------------------------
FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build --chown=app:app /workspace/target/employee-vacation-management.war app.war
USER app

ENV TZ=Europe/Istanbul \
    JAVA_OPTS=""
EXPOSE 8080

# Spring Boot Actuator sağlık adresi; veritabanına bağlanamıyorsa DOWN döner.
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.war"]
