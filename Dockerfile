# 백엔드(Spring Boot). 호스트에 JDK/Gradle이 없어도 빌드된다.
FROM gradle:8.12.1-jdk21 AS build
WORKDIR /src
COPY build.gradle settings.gradle ./
COPY src ./src
RUN gradle bootJar --no-daemon -q

FROM eclipse-temurin:21-jre
# shade.data-dir=data/out, CSV import 경로(data/*.csv)가 상대경로라 /app 기준으로 맞춘다.
WORKDIR /app
COPY --from=build /src/build/libs/afterglow-be-0.0.1-SNAPSHOT.jar app.jar
USER 1000
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
