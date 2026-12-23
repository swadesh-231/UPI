FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# Download dependencies in their own layer, so a code change does not fetch them again.
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
RUN useradd --system app && mkdir /data && chown app /data
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
USER app
ENV UPI_SERVER_KEY_FILE=/data/server.key
VOLUME /data
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
