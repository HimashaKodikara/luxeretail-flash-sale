#!/usr/bin/env bash
# One-time Azure provisioning for the LuxeRetail flash-sale microservices.
#
# Prerequisites:
#   Azure CLI (az login completed), Docker, Maven, JDK 21, openssl.
#   Optional: GitHub CLI (gh auth login).
#
# Usage:
#   1. Edit the CONFIGURATION block below (or export the same names to override).
#   2. bash infra/setup.sh
#
# Existing resources are reused where possible. Review Azure costs before running.

set -euo pipefail

# ===================== CONFIGURATION (edit these) =====================
GITHUB_REPO="${GITHUB_REPO:-HimashaKodikara/luxeretail-flash-sale}"
BUDGET_EMAIL="${BUDGET_EMAIL:-s92068305@ousl.lk}"
LOCATION="${LOCATION:-southeastasia}"
BUDGET_AMOUNT="${BUDGET_AMOUNT:-30}"


PG_LOCATION="${PG_LOCATION:-eastasia}"
PG_SKU="${PG_SKU:-Standard_B1ms}"          # Burstable: Standard_B1ms (cheapest), Standard_B2s, ...
# ======================================================================

if [[ "$GITHUB_REPO" == YOUR_GITHUB_USERNAME/* ]]; then
  echo "Set GITHUB_REPO in the CONFIGURATION block (owner/repo)." >&2; exit 1
fi
if [[ "$BUDGET_EMAIL" == "your@email.com" ]]; then
  echo "Set BUDGET_EMAIL in the CONFIGURATION block." >&2; exit 1
fi

OWNER="${OWNER:-$(az account show --query user.name -o tsv)}"

az config set extension.use_dynamic_install=yes_without_prompt -o none 2>/dev/null || true
az extension add --name containerapp --upgrade -o none 2>/dev/null || true

step() {
  printf '\n\033[1;34m==> %s\033[0m\n' "$*"
}

# Register the resource providers required by this deployment.
step "Registering Azure resource providers"
az provider register --namespace Microsoft.App -o none
az provider register --namespace Microsoft.OperationalInsights -o none
az provider register --namespace Microsoft.DBforPostgreSQL -o none

echo "    waiting for Microsoft.DBforPostgreSQL registration"
until [[ "$(az provider show --namespace Microsoft.DBforPostgreSQL \
  --query registrationState -o tsv)" == "Registered" ]]; do
  sleep 10
done

SUB_ID="$(az account show --query id -o tsv)"
TENANT_ID="$(az account show --query tenantId -o tsv)"
SUFFIX="$(printf '%s' "$SUB_ID$GITHUB_REPO" | { sha1sum 2>/dev/null || shasum; } | cut -c1-6)"

RG="rg-luxeretail-flashsale"
LAW="log-luxe-$SUFFIX"
AI="appi-luxe-$SUFFIX"
ACR="acrluxe$SUFFIX"
KV="kv-luxe-$SUFFIX"
PG="psql-luxe-$SUFFIX"
PG_USER="luxeadmin"
CAE="cae-luxe-$SUFFIX"
ST="stluxe$SUFFIX"
APPS_ID="id-luxe-apps"
GH_ID="id-luxe-github"

TAGS=(
  project=luxeretail-flashsale
  environment=prod
  owner="$OWNER"
  costCenter=ousl-cloud-cs4
  managedBy=github-actions
)

step "Resource group $RG ($LOCATION)"
az group create -n "$RG" -l "$LOCATION" --tags "${TAGS[@]}" -o none

step "Log Analytics workspace $LAW"
if ! az monitor log-analytics workspace show -g "$RG" -n "$LAW" -o none 2>/dev/null; then
  az monitor log-analytics workspace create \
    -g "$RG" -n "$LAW" -l "$LOCATION" \
    --retention-time 30 --tags "${TAGS[@]}" -o none
else
  echo "    $LAW already exists; reusing it"
fi

LAW_RES_ID="$(az monitor log-analytics workspace show -g "$RG" -n "$LAW" --query id -o tsv)"
LAW_CUSTOMER_ID="$(az monitor log-analytics workspace show -g "$RG" -n "$LAW" --query customerId -o tsv)"
LAW_KEY="$(az monitor log-analytics workspace get-shared-keys -g "$RG" -n "$LAW" --query primarySharedKey -o tsv)"

step "Application Insights $AI"
if ! az monitor app-insights component show -g "$RG" --app "$AI" -o none 2>/dev/null; then
  az monitor app-insights component create \
    -g "$RG" --app "$AI" -l "$LOCATION" \
    --workspace "$LAW_RES_ID" --tags "${TAGS[@]}" -o none
else
  echo "    $AI already exists; reusing it"
fi
AI_CONN="$(az monitor app-insights component show -g "$RG" --app "$AI" --query connectionString -o tsv)"

step "Container registry $ACR (admin user disabled)"
if ! az acr show -n "$ACR" -o none 2>/dev/null; then
  az acr create -g "$RG" -n "$ACR" \
    --sku Basic --admin-enabled false --tags "${TAGS[@]}" -o none
else
  echo "    $ACR already exists; reusing it"
fi
ACR_ID="$(az acr show -n "$ACR" --query id -o tsv)"
ACR_LOGIN="$(az acr show -n "$ACR" --query loginServer -o tsv)"

step "Key Vault $KV (RBAC mode)"
if ! az keyvault show -n "$KV" -o none 2>/dev/null; then
  az keyvault create -g "$RG" -n "$KV" -l "$LOCATION" \
    --enable-rbac-authorization true --tags "${TAGS[@]}" -o none
else
  echo "    $KV already exists; reusing it"
fi
KV_ID="$(az keyvault show -n "$KV" --query id -o tsv)"
KV_URI="$(az keyvault show -n "$KV" --query properties.vaultUri -o tsv)"
KV_URI="${KV_URI%/}"

ME="$(az ad signed-in-user show --query id -o tsv)"
az role assignment create \
  --assignee-object-id "$ME" --assignee-principal-type User \
  --role "Key Vault Secrets Officer" --scope "$KV_ID" -o none 2>/dev/null || true

echo "    waiting 30 seconds for Key Vault RBAC propagation"
sleep 30

if az keyvault secret show --vault-name "$KV" -n db-password -o none 2>/dev/null; then
  PG_PASS="$(az keyvault secret show --vault-name "$KV" -n db-password --query value -o tsv)"
else
  PG_PASS="$(openssl rand -base64 30 | tr -dc 'A-Za-z0-9' | cut -c1-24)Aa9"
  az keyvault secret set --vault-name "$KV" -n db-password --value "$PG_PASS" -o none
fi
az keyvault secret set --vault-name "$KV" \
  -n appinsights-connection-string --value "$AI_CONN" -o none

step "PostgreSQL Flexible Server $PG (Burstable $PG_SKU in $PG_LOCATION; paid compute)"
if ! az postgres flexible-server show -g "$RG" -n "$PG" -o none 2>/dev/null; then
  az postgres flexible-server create \
    -g "$RG" -n "$PG" -l "$PG_LOCATION" \
    --admin-user "$PG_USER" --admin-password "$PG_PASS" \
    --tier Burstable --sku-name "$PG_SKU" \
    --storage-size 32 --version 16 \
    --backup-retention 7 --public-access 0.0.0.0 \
    --tags "${TAGS[@]}" --yes -o none
else
  echo "    $PG already exists; reusing it"
fi

for db in inventorydb orderdb; do
  if ! az postgres flexible-server db show -g "$RG" --server-name "$PG" --name "$db" -o none 2>/dev/null; then
    az postgres flexible-server db create -g "$RG" --server-name "$PG" --name "$db" -o none
  else
    echo "    database $db already exists; reusing it"
  fi
done
PG_HOST="$PG.postgres.database.azure.com"

step "Managed identities"
if ! az identity show -g "$RG" -n "$APPS_ID" -o none 2>/dev/null; then
  az identity create -g "$RG" -n "$APPS_ID" -l "$LOCATION" --tags "${TAGS[@]}" -o none
else
  echo "    $APPS_ID already exists; reusing it"
fi

if ! az identity show -g "$RG" -n "$GH_ID" -o none 2>/dev/null; then
  az identity create -g "$RG" -n "$GH_ID" -l "$LOCATION" --tags "${TAGS[@]}" -o none
else
  echo "    $GH_ID already exists; reusing it"
fi

APPS_ID_RES="$(az identity show -g "$RG" -n "$APPS_ID" --query id -o tsv)"
APPS_PRINCIPAL="$(az identity show -g "$RG" -n "$APPS_ID" --query principalId -o tsv)"
GH_CLIENT_ID="$(az identity show -g "$RG" -n "$GH_ID" --query clientId -o tsv)"
GH_PRINCIPAL="$(az identity show -g "$RG" -n "$GH_ID" --query principalId -o tsv)"

step "Assigning least-privilege roles"
az role assignment create \
  --assignee-object-id "$APPS_PRINCIPAL" --assignee-principal-type ServicePrincipal \
  --role AcrPull --scope "$ACR_ID" -o none 2>/dev/null || true
az role assignment create \
  --assignee-object-id "$APPS_PRINCIPAL" --assignee-principal-type ServicePrincipal \
  --role "Key Vault Secrets User" --scope "$KV_ID" -o none 2>/dev/null || true
az role assignment create \
  --assignee-object-id "$GH_PRINCIPAL" --assignee-principal-type ServicePrincipal \
  --role AcrPush --scope "$ACR_ID" -o none 2>/dev/null || true
az role assignment create \
  --assignee-object-id "$GH_PRINCIPAL" --assignee-principal-type ServicePrincipal \
  --role Contributor --scope "/subscriptions/$SUB_ID/resourceGroups/$RG" \
  -o none 2>/dev/null || true

step "GitHub OIDC federation"
for fc in \
  "gh-main:repo:$GITHUB_REPO:ref:refs/heads/main" \
  "gh-production:repo:$GITHUB_REPO:environment:production"; do
  name="${fc%%:*}"
  subject="${fc#*:}"

  if ! az identity federated-credential show \
    -g "$RG" --identity-name "$GH_ID" -n "$name" -o none 2>/dev/null; then
    az identity federated-credential create \
      -g "$RG" --identity-name "$GH_ID" -n "$name" \
      --issuer https://token.actions.githubusercontent.com \
      --subject "$subject" \
      --audiences api://AzureADTokenExchange -o none
  else
    echo "    federated credential $name already exists; reusing it"
  fi
done

step "Storage account $ST (static website)"
if ! az storage account show -g "$RG" -n "$ST" -o none 2>/dev/null; then
  az storage account create \
    -g "$RG" -n "$ST" -l "$LOCATION" \
    --sku Standard_LRS --kind StorageV2 \
    --min-tls-version TLS1_2 --allow-blob-public-access false \
    --tags "${TAGS[@]}" -o none
else
  echo "    $ST already exists; reusing it"
fi

ST_KEY="$(az storage account keys list -g "$RG" -n "$ST" --query '[0].value' -o tsv)"
az storage blob service-properties update \
  --account-name "$ST" --account-key "$ST_KEY" \
  --static-website --index-document index.html -o none
WEB_URL="$(az storage account show -g "$RG" -n "$ST" --query primaryEndpoints.web -o tsv)"
WEB_URL="${WEB_URL%/}"

step "Container Apps environment $CAE"
if ! az containerapp env show -g "$RG" -n "$CAE" -o none 2>/dev/null; then
  az containerapp env create \
    -g "$RG" -n "$CAE" -l "$LOCATION" \
    --logs-workspace-id "$LAW_CUSTOMER_ID" \
    --logs-workspace-key "$LAW_KEY" \
    --tags "${TAGS[@]}" -o none
else
  echo "    $CAE already exists; reusing it"
fi

step "Building and pushing initial service images"
( cd "$(dirname "$0")/.." && mvn -B -q -DskipTests package )
az acr login -n "$ACR"

for svc in inventory-service order-service; do
  docker build --platform linux/amd64 \
    -t "$ACR_LOGIN/$svc:initial" "$(dirname "$0")/../$svc"
  docker push "$ACR_LOGIN/$svc:initial"
done

echo "    waiting 60 seconds for AcrPull / Key Vault role propagation"
sleep 60

create_app() {
  local name="$1"
  local db="$2"
  shift 2

  if az containerapp show -g "$RG" -n "$name" -o none 2>/dev/null; then
    echo "    $name already exists; reusing it"
    return
  fi

  az containerapp create \
    -g "$RG" -n "$name" --environment "$CAE" \
    --image "$ACR_LOGIN/$name:initial" \
    --user-assigned "$APPS_ID_RES" \
    --registry-server "$ACR_LOGIN" \
    --registry-identity "$APPS_ID_RES" \
    --ingress external --target-port 8080 \
    --cpu 0.5 --memory 1.0Gi \
    --min-replicas 0 --max-replicas 10 \
    --scale-rule-name http-concurrency \
    --scale-rule-type http --scale-rule-http-concurrency 50 \
    --revisions-mode multiple --revision-suffix init \
    --secrets \
      "db-password=keyvaultref:$KV_URI/secrets/db-password,identityref:$APPS_ID_RES" \
      "appinsights-cs=keyvaultref:$KV_URI/secrets/appinsights-connection-string,identityref:$APPS_ID_RES" \
    --env-vars \
      "SPRING_PROFILES_ACTIVE=prod" \
      "SERVICE_NAME=$name" \
      "DB_URL=jdbc:postgresql://$PG_HOST:5432/$db?sslmode=require" \
      "DB_USERNAME=$PG_USER" \
      "DB_PASSWORD=secretref:db-password" \
      "APPLICATIONINSIGHTS_CONNECTION_STRING=secretref:appinsights-cs" \
      "CORS_ALLOWED_ORIGINS=$WEB_URL" "$@" \
    --tags "${TAGS[@]}" -o none

  az containerapp ingress traffic set \
    -g "$RG" -n "$name" --revision-weight "$name--init=100" -o none
}

step "Container app: inventory-service"
create_app inventory-service inventorydb
INV_FQDN="$(az containerapp show -g "$RG" -n inventory-service --query properties.configuration.ingress.fqdn -o tsv)"

step "Container app: order-service"
create_app order-service orderdb "INVENTORY_BASE_URL=https://$INV_FQDN"
ORD_FQDN="$(az containerapp show -g "$RG" -n order-service --query properties.configuration.ingress.fqdn -o tsv)"

step "Uploading storefront"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cp "$(dirname "$0")/../frontend/index.html" "$TMP/"

cat > "$TMP/config.js" <<EOF
window.LUXE_CONFIG = { inventoryUrl: "https://$INV_FQDN", orderUrl: "https://$ORD_FQDN" };
EOF

az storage blob upload-batch \
  --account-name "$ST" --account-key "$ST_KEY" \
  -d '$web' -s "$TMP" --overwrite -o none

step "Creating monthly budget alerts (not a spending cap)"
BUDGET_BODY="$(cat <<EOF
{
  "properties": {
    "category": "Cost",
    "amount": $BUDGET_AMOUNT,
    "timeGrain": "Monthly",
    "timePeriod": {
      "startDate": "$(date -u +%Y-%m-01)T00:00:00Z"
    },
    "notifications": {
      "actual50": {
        "enabled": true, "operator": "GreaterThan", "threshold": 50,
        "thresholdType": "Actual", "contactEmails": ["$BUDGET_EMAIL"]
      },
      "actual80": {
        "enabled": true, "operator": "GreaterThan", "threshold": 80,
        "thresholdType": "Actual", "contactEmails": ["$BUDGET_EMAIL"]
      },
      "actual100": {
        "enabled": true, "operator": "GreaterThan", "threshold": 100,
        "thresholdType": "Actual", "contactEmails": ["$BUDGET_EMAIL"]
      },
      "forecast100": {
        "enabled": true, "operator": "GreaterThan", "threshold": 100,
        "thresholdType": "Forecasted", "contactEmails": ["$BUDGET_EMAIL"]
      }
    }
  }
}
EOF
)"

az rest --method put \
  --url "https://management.azure.com/subscriptions/$SUB_ID/resourceGroups/$RG/providers/Microsoft.Consumption/budgets/budget-luxeretail?api-version=2023-05-01" \
  --body "$BUDGET_BODY" -o none \
  || echo "    Budget was not created. Check Cost Management > Budgets in the Azure portal."

step "GitHub repository variables"
VARS=(
  "AZURE_CLIENT_ID=$GH_CLIENT_ID"
  "AZURE_TENANT_ID=$TENANT_ID"
  "AZURE_SUBSCRIPTION_ID=$SUB_ID"
  "AZURE_RESOURCE_GROUP=$RG"
  "ACR_NAME=$ACR"
  "ACR_LOGIN_SERVER=$ACR_LOGIN"
)

if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  for kv in "${VARS[@]}"; do
    gh variable set "${kv%%=*}" --repo "$GITHUB_REPO" --body "${kv#*=}"
  done
  gh api -X PUT "repos/$GITHUB_REPO/environments/production" >/dev/null \
    && echo "    created/updated GitHub environment 'production'"
else
  echo "    GitHub CLI is not authenticated. Add these as repository variables manually:"
  for kv in "${VARS[@]}"; do
    printf '      %-22s %s\n' "${kv%%=*}" "${kv#*=}"
  done
  echo "    Also create an environment named 'production' under Settings > Environments."
fi

cat <<EOF

=====================================================================
Provisioning completed.

  Resource group : $RG
  Region         : $LOCATION
  PostgreSQL     : $PG_HOST ($PG_SKU, $PG_LOCATION)
  Storefront     : $WEB_URL
  Inventory API  : https://$INV_FQDN/api/products
  Order API      : https://$ORD_FQDN/api/orders
  App Insights   : $AI

  Still to do:
    Add SONAR_TOKEN secret and SONAR_ORGANIZATION / SONAR_PROJECT_KEY
    variables to GitHub, then push to main.

  Tear down:
    bash infra/teardown.sh

IMPORTANT:
  The PostgreSQL $PG_SKU SKU is paid compute.
  The monthly budget sends alerts; it does NOT stop spending.
=====================================================================
EOF