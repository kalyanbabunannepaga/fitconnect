FROM node:24 AS ui
WORKDIR /ui
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend ./
RUN npm run build

FROM gradle:8.14-jdk21 AS build
WORKDIR /app
COPY settings.gradle build.gradle ./
COPY src ./src
COPY --from=ui /ui/dist/browser ./src/main/resources/static
RUN gradle bootJar --no-daemon

FROM eclipse-temurin:21-jre
RUN useradd -r app
COPY --from=build /app/build/libs/*.jar /app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app.jar"]
