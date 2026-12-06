FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build/backend/insurance-service
COPY backend/insurance-service/pom.xml ./pom.xml
COPY contracts/soap/insurance/ /build/contracts/soap/insurance/
COPY backend/insurance-service/src/ ./src/
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/backend/insurance-service/target/insurance-service-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
