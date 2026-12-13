# syntax=docker/dockerfile:1
# Student LMS: the API and the web app in one image. Build: docker compose build (see README, "Run with Docker").

# ---- build: Maven compiles the API; its frontend plugin downloads Node and builds the web app into the jar ----
FROM eclipse-temurin:25-jdk AS build
# Node, which the build downloads, needs libatomic
RUN apt-get update && apt-get install -y --no-install-recommends libatomic1 && rm -rf /var/lib/apt/lists/*
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY frontend/ frontend/
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=cache,target=/root/.npm \
    sed -i 's/\r$//' mvnw && chmod +x mvnw \
    && ./mvnw -B -q -DskipTests package \
    && cp "$(ls target/student-lms-*.jar | grep -v original)" /src/app.jar

# ---- run: only the Java runtime and the jar, as an ordinary user ----
FROM eclipse-temurin:25-jre
RUN groupadd --system lms && useradd --system --gid lms --home-dir /app lms
WORKDIR /app
COPY --from=build /src/app.jar app.jar
USER lms
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
