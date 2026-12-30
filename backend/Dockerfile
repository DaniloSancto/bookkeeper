# Stage 1: build the jar. Maven and the JDK stay here and never reach the server.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
# Dependencies first: Docker reuses this layer until pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Tests run before the image is built, not inside it.
RUN mvn -B -q package -DskipTests \
    && java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination extracted

# Stage 2: what runs on the server: only the Java runtime and the app.
FROM eclipse-temurin:25-jre
WORKDIR /app
# Not root: a flaw in the app must not own the container.
RUN useradd --system --uid 10001 --no-create-home bookkeeper
# From what changes least to what changes most, so an update only sends the last layer.
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER bookkeeper
# The image is production: forgetting this variable must not bring up the dev profile.
ENV SPRING_PROFILES_ACTIVE=prod
# Heap follows the container's memory limit instead of the whole machine's.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70"
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
