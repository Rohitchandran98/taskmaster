# --- build stage ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# --- runtime stage ---
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 taskmaster && mkdir -p /data/attachments && chown -R taskmaster /data
USER taskmaster
WORKDIR /app
COPY --from=build /src/target/taskmaster-*.jar app.jar
ENV ATTACHMENTS_DIR=/data/attachments
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
