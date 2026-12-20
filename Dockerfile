FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
COPY fixtures fixtures
RUN mvn -B clean package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/basin-1.jar app.jar
COPY fixtures fixtures
USER 10001
ENTRYPOINT ["java","-jar","app.jar"]
