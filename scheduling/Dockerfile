# syntax=docker/dockerfile:1.7

FROM eclipse-temurin:21-jdk-jammy AS builder
USER root
WORKDIR /workspace
COPY . .
COPY --chmod=0755 gradlew ./gradlew
RUN --mount=type=cache,id=urokplan-modules-gradle,target=/root/.gradle,sharing=locked \
    --mount=type=cache,id=urokplan-scheduling-project,target=/workspace/.gradle,sharing=locked \
    ./gradlew :scheduling:buildFatJar --no-daemon --build-cache

FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app
COPY --from=builder /workspace/scheduling/build/libs/service.jar /app/service.jar
USER 10001:10001
EXPOSE 8080 9090
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
