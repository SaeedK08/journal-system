## Build Stage
FROM bellsoft/liberica-openjdk-alpine:25 AS build

WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN ./mvnw dependency:go-offline -B

COPY src/ ./src/

RUN ./mvnw clean package -DskipTests

## Run Stage
FROM bellsoft/liberica-openjdk-alpine:25

WORKDIR /app

COPY --from=build ./app/target/*.jar app.jar

EXPOSE 8083

ENTRYPOINT ["java", "-jar", "app.jar"]
