# Build the jar first with: mvn -pl payment-service -am package -DskipTests
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/payment-service-1.0.0.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
