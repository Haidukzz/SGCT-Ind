# Dockerfile único para os 4 microsserviços (multi-stage).
# Uso:  docker build --build-arg MODULE=core-scheduling-engine -t sgct-ind/core-scheduling-engine:1.0.0 .
# (o docker compose já passa o MODULE de cada serviço)

# ---------- 1) Build: compila só o módulo pedido e suas dependências (-am) ----------
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl ${MODULE} -am package -DskipTests

# ---------- 2) Runtime: só a JRE + o jar (imagem menor e mais segura) ----------
FROM eclipse-temurin:21-jre
ARG MODULE
RUN useradd --system --uid 1001 sgct
WORKDIR /app
COPY --from=build /src/${MODULE}/target/${MODULE}-1.0.0.jar app.jar
USER sgct
# MaxRAMPercentage: a JVM respeita o limite de memória do container/pod
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
