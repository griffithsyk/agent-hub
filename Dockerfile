# Stage 1: Build frontend
FROM node:20-alpine AS frontend-build
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json* ./
RUN npm install
COPY frontend/ ./
RUN npm run build

# Stage 2: Build backend
FROM gradle:8-jdk8 AS backend-build
WORKDIR /app
COPY build.gradle settings.gradle ./
COPY gradle ./gradle
COPY gradlew ./
COPY src ./src
COPY --from=frontend-build /app/src/main/resources/static ./src/main/resources/static
RUN gradle bootJar -x test --no-daemon

# Stage 3: Runtime
FROM eclipse-temurin:8-jre-alpine
WORKDIR /app
COPY --from=backend-build /app/build/libs/agent-hub-*.jar app.jar

EXPOSE 8080
VOLUME /app/data

ENTRYPOINT ["java", "-jar", "app.jar"]
