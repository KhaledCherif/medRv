FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build/backend/profile-service
COPY backend/profile-service/pom.xml ./pom.xml
COPY backend/profile-service/src/ ./src/
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/backend/profile-service/target/profile-service-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
