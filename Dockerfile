# One Dockerfile for every Spring Boot service.
# Build with:  docker build --build-arg SERVICE=auth-service -t auth-service .
FROM maven:3.9-eclipse-temurin-17 AS build
ARG SERVICE
WORKDIR /app
COPY ${SERVICE}/pom.xml .
RUN mvn -q -B dependency:go-offline || true
COPY ${SERVICE}/src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
RUN useradd -r -u 1001 app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER app
ENTRYPOINT ["java", "-jar", "app.jar"]
