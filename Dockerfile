# ---- build stage: full JDK + Maven wrapper ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
# chmod: the executable bit can be lost when building from a Windows checkout
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline   # cached layer: re-runs only when pom.xml changes
COPY src src
RUN ./mvnw -B -q package -DskipTests                        # tests run in CI, not in the image build

# ---- runtime stage: small JRE, non-root ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=5 \
  CMD wget -qO- http://localhost:8080/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
