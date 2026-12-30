# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /build

COPY scheduler/pom.xml ./pom.xml
RUN --mount=type=cache,target=/root/.m2 mvn dependency:go-offline -B

COPY scheduler/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

COPY --from=builder /build/target/price-tracker-scheduler-0.0.1-SNAPSHOT.jar app.jar
COPY migrations ./migrations

ENV SPRING_PROFILES_ACTIVE=docker
CMD ["java", "-jar", "app.jar"]
