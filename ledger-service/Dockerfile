# Build the jar first with: mvn -pl ledger-service -am package -DskipTests
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/ledger-service-1.0.0.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
