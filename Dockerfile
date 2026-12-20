# Shared by all services: docker build --build-arg MODULE=booking-service .
# The build stage does not depend on MODULE, so Maven runs once for all images.
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package

FROM eclipse-temurin:17-jre
ARG MODULE
WORKDIR /app
COPY --from=build /workspace/${MODULE}/target/${MODULE}-*.jar app.jar
USER 1000
ENTRYPOINT ["java", "-jar", "app.jar"]
