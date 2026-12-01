FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon --version
COPY sdk-java sdk-java
COPY server server
COPY script/src script/src
RUN ./gradlew --no-daemon :server:bootJar -x test

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 cues
WORKDIR /app
COPY --from=build /src/server/build/libs/cues.jar cues.jar
USER cues
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/cues.jar"]
