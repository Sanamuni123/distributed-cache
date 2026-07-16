# Build from the repo root: docker build -f cache-coordinator/Dockerfile -t cache-coordinator .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY cache-common/pom.xml cache-common/pom.xml
COPY cache-node/pom.xml cache-node/pom.xml
COPY cache-coordinator/pom.xml cache-coordinator/pom.xml
RUN mvn -B -q -pl cache-coordinator -am dependency:go-offline
COPY cache-common/src cache-common/src
COPY cache-coordinator/src cache-coordinator/src
RUN mvn -B -q -pl cache-coordinator -am clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/cache-coordinator/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
