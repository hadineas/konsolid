# --- build stage ---------------------------------------------------------------
# Bundles Maven + JDK 21 so no local toolchain is required to build.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# --- runtime stage -------------------------------------------------------------
FROM eclipse-temurin:21-jre
WORKDIR /app
# Run as non-root for safety
RUN useradd --system --uid 1001 etl
COPY --from=build /app/target/etl-service.jar app.jar
RUN mkdir -p /app/data/in /app/data/out && chown -R etl:etl /app
USER etl
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
