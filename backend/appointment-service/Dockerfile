FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build/backend/appointment-service
COPY backend/appointment-service/pom.xml ./pom.xml
COPY contracts/grpc/ /build/contracts/grpc/
COPY contracts/soap/insurance/ /build/contracts/soap/insurance/
COPY backend/appointment-service/src/ ./src/
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/backend/appointment-service/target/appointment-service-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["sh", "-c", "exec java -Djavax.net.ssl.trustStore=/run/medirdv-tls/truststore.p12 -Djavax.net.ssl.trustStorePassword=\"$LOCAL_TLS_PASSWORD\" -Djavax.net.ssl.trustStoreType=PKCS12 -jar /app/app.jar"]
