#!/bin/sh
# Attach the Application Insights agent only when a connection string is provided
# (it is injected from Key Vault in Azure; absent when running locally).
set -e
if [ -n "${APPLICATIONINSIGHTS_CONNECTION_STRING:-}" ]; then
  export APPLICATIONINSIGHTS_ROLE_NAME="${APPLICATIONINSIGHTS_ROLE_NAME:-${SERVICE_NAME:-app}}"
  exec java $JAVA_OPTS -javaagent:/opt/applicationinsights-agent.jar -jar /app/app.jar
fi
exec java $JAVA_OPTS -jar /app/app.jar
