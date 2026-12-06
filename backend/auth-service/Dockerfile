FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build/backend/auth-service
COPY backend/auth-service/pom.xml ./pom.xml
COPY contracts/rest/auth.openapi.yaml /build/contracts/rest/auth.openapi.yaml
COPY backend/auth-service/src/ ./src/
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/backend/auth-service/target/auth-service-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
