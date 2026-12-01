FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw mvnw
RUN sh ./mvnw dependency:go-offline
COPY src src
RUN sh ./mvnw clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build --chown=appuser:appgroup /workspace/target/*.jar app.jar
RUN mkdir -p /app/data && chown appuser:appgroup /app/data
USER appuser
EXPOSE 8083
VOLUME ["/app/data"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
