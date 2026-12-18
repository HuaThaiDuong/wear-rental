# Build: docker build -t rentwear-backend backend
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
# mvnw trên git là mode 644
RUN chmod +x mvnw && ./mvnw -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Render cấp cổng qua biến PORT (server.port: ${PORT:8080})
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+UseSerialGC", "-Xss512k", "-jar", "app.jar"]
