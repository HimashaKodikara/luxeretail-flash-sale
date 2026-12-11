# Runtime-only image: the JAR is built and tested by Maven in CI first
# ("build once, scan, then ship the exact artifact that passed the gates").
FROM eclipse-temurin:21-jre-alpine

# Azure Monitor Application Insights Java agent (JVM memory/CPU, requests, dependencies, logs)
ARG AI_AGENT_VERSION=3.7.10
ADD --chmod=644 https://github.com/microsoft/ApplicationInsights-Java/releases/download/${AI_AGENT_VERSION}/applicationinsights-agent-${AI_AGENT_VERSION}.jar /opt/applicationinsights-agent.jar

# Pick up patched Alpine packages (base image lags behind security fixes)
RUN apk upgrade --no-cache

# Never run as root inside the container
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --chown=app:app target/*.jar /app/app.jar
COPY --chown=app:app --chmod=755 entrypoint.sh /app/entrypoint.sh
USER app

ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=3s --start-period=40s \
  CMD wget -qO- http://localhost:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
