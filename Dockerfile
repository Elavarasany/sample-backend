FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package
FROM eclipse-temurin:21-jre
COPY --from=build /app/target/app.jar /app.jar
EXPOSE 8080
CMD ["java","-XX:MaxRAMPercentage=70","-jar","/app.jar"]
