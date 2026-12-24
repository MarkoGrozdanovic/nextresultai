# syntax=docker/dockerfile:1
# Build context: the project root, because the service needs libs/common-events.
# The Dockerfiles of all Java services are the same except for the name and the port.

FROM eclipse-temurin:21.0.13.1_2-jdk-alpine-3.24 AS build
WORKDIR /build
# Maven reads the POM files of all modules, also of those it does not build.
COPY --parents .mvn mvnw pom.xml libs/*/pom.xml services/*/pom.xml ./
COPY libs/common-events/src libs/common-events/src
COPY services/prediction-service/src services/prediction-service/src
# The cache keeps Maven and all libraries between builds. It is locked, because two Maven processes
# must not write to one repository at the same time. The tests need Docker, so they run outside.
RUN --mount=type=cache,id=nextresultai-m2,target=/root/.m2,sharing=locked \
    ./mvnw -B -q -ntp -pl services/prediction-service -am package -Dmaven.test.skip=true
# Split the jar into layers: libraries, which rarely change, and the application.
RUN cp services/prediction-service/target/prediction-service-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --destination layers

FROM eclipse-temurin:21.0.13.1_2-jre-alpine-3.24
WORKDIR /app
RUN addgroup -S -g 10001 app && adduser -S -D -H -u 10001 -G app app
# From the least to the most often changed layer.
COPY --from=build /build/layers/dependencies/ ./
COPY --from=build /build/layers/spring-boot-loader/ ./
COPY --from=build /build/layers/snapshot-dependencies/ ./
COPY --from=build /build/layers/application/ ./
# A number, so that Kubernetes can check that it is not root.
USER 10001:10001
EXPOSE 8084
# Answers 503 if a needed system is down, and wget then fails.
HEALTHCHECK --interval=10s --timeout=5s --start-period=90s --start-interval=2s --retries=5 \
    CMD wget -q -O /dev/null http://127.0.0.1:8084/actuator/health || exit 1
# The heap may use 75% of the container's memory limit. After an OutOfMemoryError the JVM stops,
# and Docker starts the container again.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
