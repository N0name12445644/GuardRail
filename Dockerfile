FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/llm-guardrail-1.0-SNAPSHOT.jar app.jar
RUN mkdir -p /app/data
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]