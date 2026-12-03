# syntax=docker/dockerfile:1

# ---------- Stage 1: build the application (JDK + Maven) ----------
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

# 1. The Maven wrapper and the pom.xml first: dependencies change rarely,
#    so this layer stays cached while only the source code changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

# 2. Then the source code, which changes often.
#    Tests are not run here: they need Docker (Testcontainers) and run in the CI.
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -Dmaven.test.skip=true

# 3. Split the jar into the dependencies (lib/, change rarely) and the
#    application (app.jar, small, changes often) for better layer caching.
RUN cp target/backend-*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --destination extracted

# ---------- Stage 2: run the application (JRE only) ----------
FROM eclipse-temurin:21-jre-noble

# A non-root user: if the application is compromised, the attacker is not root
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app

WORKDIR /app
COPY --from=build /workspace/extracted/lib/ lib/
COPY --from=build /workspace/extracted/app.jar app.jar

USER app

# The JVM sizes its heap from the container memory limit, not the host memory
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
