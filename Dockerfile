# syntax=docker/dockerfile:1

# The Gradle image saves downloading the wrapper. Keep its version in step with gradle-wrapper.properties.
FROM gradle:8.14-jdk21-alpine AS build
WORKDIR /src
# Build files first, so dependency downloads are cached until they change.
COPY settings.gradle.kts build.gradle.kts ./
COPY sdk-java/build.gradle.kts sdk-java/
COPY server/build.gradle.kts server/
RUN --mount=type=cache,target=/home/gradle/.gradle \
    gradle --no-daemon --quiet :server:dependencies > /dev/null
COPY sdk-java sdk-java
COPY server server
COPY script/src script/src
RUN --mount=type=cache,target=/home/gradle/.gradle \
    gradle --no-daemon :server:bootJar -x test \
    && java -Djarmode=tools -jar server/build/libs/cues.jar extract --layers --destination /extracted

FROM eclipse-temurin:21-jre-alpine
RUN adduser -S -u 10001 cues
WORKDIR /app
# Libraries change rarely and the app often, so each gets its own layer.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER cues
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/cues.jar"]
