# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY gradlew build.gradle.kts settings.gradle.kts gradle.properties ./
COPY gradle/ gradle/
COPY src/main/ src/main/
RUN --mount=type=cache,target=/root/.gradle chmod +x gradlew && ./gradlew --no-daemon --console=plain bootJar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S carhms && adduser -S -u 10001 -G carhms carhms
COPY --from=build /app/build/libs/car-hms.jar /app/car-hms.jar
USER carhms
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/car-hms.jar"]
