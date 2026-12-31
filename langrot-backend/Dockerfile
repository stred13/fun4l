FROM gradle:9.2.1-jdk21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/home/gradle/.gradle gradle --no-daemon -q bootJar

FROM eclipse-temurin:21-jre
WORKDIR /srv
COPY --from=build /src/build/libs/app.jar .
RUN useradd --system backend
USER backend
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
