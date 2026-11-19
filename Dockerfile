# syntax=docker/dockerfile:1

# Base com JDK 25. Usada pelos alvos dev e build.
FROM eclipse-temurin:25-jdk AS jdk
ENV GRADLE_USER_HOME=/gradle-cache
WORKDIR /app

# Desenvolvimento: o código entra por bind mount (compose.yaml); o Gradle roda pelo wrapper.
FROM jdk AS dev
CMD ["sh", "-c", "chmod +x gradlew && ./gradlew bootRun --no-daemon --project-cache-dir /gradle-cache/project-app"]

# Build de produção: gera o jar executável.
FROM jdk AS build
COPY . .
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon -x test

# Produção: só JRE 25 e o jar, com usuário não root.
FROM eclipse-temurin:25-jre AS prod
RUN groupadd --system app && useradd --system --gid app --uid 10001 app
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
USER app
EXPOSE 8080
# SerialGC e só o compilador C1: subida mais rápida e menos memória para uma aplicação pequena
# (medido: ~4,4 s e ~175 MB, contra ~4,3 a 5,9 s e ~240 MB sem as flags; ver README).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-jar", "/app/app.jar"]
