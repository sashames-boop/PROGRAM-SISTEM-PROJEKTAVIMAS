# syntax=docker/dockerfile:1
FROM maven:3.10.2-eclipse-temurin-21-noble AS build
WORKDIR /build
COPY Natomanija/pom.xml ./pom.xml
COPY Natomanija/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
RUN groupadd --system --gid 10001 natomanija \
    && useradd --system --uid 10001 --gid 10001 --no-create-home natomanija \
    && mkdir -p /app/data/scores \
    && chown -R 10001:10001 /app
COPY --from=build --chown=10001:10001 /build/target/Natomanija-1.0-SNAPSHOT.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=5 \
    CMD curl --fail --silent --output /dev/null "http://127.0.0.1:${PORT:-8080}/" || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
