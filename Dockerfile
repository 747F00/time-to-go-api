# Build Stage

FROM eclipse-temurin:17-jdk-alpine as build
WORKDIR /app

COPY ./gradlew ./
COPY ./gradle ./gradle

COPY ./build.gradle.kts ./
COPY ./settings.gradle.kts ./
COPY ./src ./src
COPY ./.editorconfig ./

RUN chmod u+x ./gradlew
RUN ./gradlew build -x test

# Run Stage

FROM eclipse-temurin:17-jdk-alpine
VOLUME /tmp

ARG JAR_FILE=/app/build/libs/*-SNAPSHOT.jar

COPY --from=build ${JAR_FILE} app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]