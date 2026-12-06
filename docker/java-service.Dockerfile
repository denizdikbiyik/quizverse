# syntax=docker/dockerfile:1.7
# One Dockerfile for all Java services: docker build --build-arg SERVICE=wallet-service -f docker/java-service.Dockerfile .
# The Maven cache is shared (and locked) between builds, so dependencies are downloaded only once.
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /src
COPY pom.xml .
COPY libs libs
COPY services services
ARG SERVICE
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -q -B -pl services/${SERVICE} -am package -Dmaven.test.skip=true -Djacoco.skip=true

FROM eclipse-temurin:21-jre
ARG SERVICE
RUN groupadd -r app && useradd -r -g app -u 10001 app
WORKDIR /app
COPY --from=build /src/services/${SERVICE}/target/${SERVICE}-1.0.0.jar app.jar
USER 10001
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
