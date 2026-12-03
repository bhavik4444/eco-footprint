# ---- Stage 1: build the jar with Maven
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package

# ---- Stage 2: small image that only runs the jar
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/eco-footprint.jar app.jar
ENV PORT=8080 DB_PATH=/app/data/ecofootprint
EXPOSE 8080
CMD ["java", "-Xmx256m", "-jar", "app.jar"]
