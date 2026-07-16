# Build from the repo root: docker build -f cache-node/Dockerfile -t cache-node .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY cache-common/pom.xml cache-common/pom.xml
COPY cache-node/pom.xml cache-node/pom.xml
COPY cache-coordinator/pom.xml cache-coordinator/pom.xml
RUN mvn -B -q -pl cache-node -am dependency:go-offline
COPY cache-common/src cache-common/src
COPY cache-node/src cache-node/src
RUN mvn -B -q -pl cache-node -am clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/cache-node/target/*.jar app.jar
EXPOSE 9001
ENTRYPOINT ["java", "-jar", "app.jar"]
