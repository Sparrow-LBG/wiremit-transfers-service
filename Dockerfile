# Build stage. Tests are skipped here because they need Docker; CI runs them.
FROM eclipse-temurin:21.0.13.1_2-jdk-noble AS build
WORKDIR /build
COPY pom.xml mvnw ./
COPY .mvn .mvn
# Dependencies get their own layer, so a source change does not download them all again.
RUN ./mvnw -B dependency:go-offline
COPY src src
RUN ./mvnw -B -DskipTests package

# Runtime stage: a JRE and the jar, run as a non-root user.
FROM eclipse-temurin:21.0.13.1_2-jre-alpine-3.24
WORKDIR /app
# Installs fixed Alpine packages that the base image has not picked up yet.
# The trade-off: the build is not bit-for-bit reproducible.
RUN apk upgrade --no-cache
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
COPY --from=build /build/target/transfers-*.jar app.jar
USER app
EXPOSE 8080
# The heap may use up to 75% of the container's memory limit (see mem_limit in Compose).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
