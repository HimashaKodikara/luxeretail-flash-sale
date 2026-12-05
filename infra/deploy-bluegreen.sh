#!/usr/bin/env bash
# Zero-downtime blue/green release on Azure Container Apps (multiple-revision mode).
#
#   1. create a new "green" revision that receives 0% of traffic
#   2. smoke-test it on its own revision URL
#   3. pass  -> switch 100% traffic to green, then deactivate the old "blue" revision(s)
#      fail  -> deactivate green; blue keeps serving 100% (automatic rollback)
#
# Usage: deploy-bluegreen.sh <resource-group> <app-name> <revision-suffix> [extra 'az containerapp update' args]
#   e.g. deploy-bluegreen.sh rg-luxe inventory-service r12-1-ab12cd3 --image myacr.azurecr.io/inventory-service:sha
#        deploy-bluegreen.sh rg-luxe order-service flash-on --min-replicas 2 --max-replicas 30
set -euo pipefail

RG="$1"; APP="$2"; SUFFIX="$3"; shift 3
NEW_REV="${APP}--${SUFFIX}"

echo "==> Current traffic for ${APP}"
az containerapp ingress traffic show -n "$APP" -g "$RG" -o table

OLD_REVS=$(az containerapp revision list -n "$APP" -g "$RG" \
  --query "[?properties.active && properties.trafficWeight > \`0\`].name" -o tsv)
echo "==> Blue (live) revision(s): ${OLD_REVS:-none}"

echo "==> Creating green revision ${NEW_REV} (0% traffic)"
az containerapp update -n "$APP" -g "$RG" --revision-suffix "$SUFFIX" "$@" -o none

# Keep 100% of traffic on blue while green is tested
if [ -n "$OLD_REVS" ]; then
  KEEP=()
  for r in $OLD_REVS; do KEEP+=("$r=$(az containerapp revision show -n "$APP" -g "$RG" --revision "$r" --query properties.trafficWeight -o tsv)"); done
  az containerapp ingress traffic set -n "$APP" -g "$RG" --revision-weight "${KEEP[@]}" "${NEW_REV}=0" -o none
fi

echo "==> Waiting for ${NEW_REV} to provision"
for _ in $(seq 1 60); do
  STATE=$(az containerapp revision show -n "$APP" -g "$RG" --revision "$NEW_REV" --query properties.provisioningState -o tsv)
  [ "$STATE" = "Provisioned" ] && break
  [ "$STATE" = "Failed" ] && break
  sleep 10
done
echo "    provisioningState=${STATE}"

GREEN_FQDN=$(az containerapp revision show -n "$APP" -g "$RG" --revision "$NEW_REV" --query properties.fqdn -o tsv)
echo "==> Smoke testing green at https://${GREEN_FQDN} (first call may cold-start from zero)"

smoke() {
  curl -fsS --max-time 10 --retry 30 --retry-delay 5 --retry-all-errors \
    "https://${GREEN_FQDN}/actuator/health/readiness" >/dev/null || return 1
  if [ "$APP" = "inventory-service" ]; then
    curl -fsS --max-time 10 "https://${GREEN_FQDN}/api/products" >/dev/null || return 1
  fi
}

if [ "$STATE" != "Provisioned" ] || ! smoke; then
  echo "!!  Green revision failed - rolling back (blue keeps 100% traffic)"
  az containerapp revision deactivate -n "$APP" -g "$RG" --revision "$NEW_REV" -o none || true
  exit 1
fi

echo "==> Smoke test passed - switching 100% traffic to ${NEW_REV}"
WEIGHTS=("${NEW_REV}=100")
for r in $OLD_REVS; do WEIGHTS+=("$r=0"); done
az containerapp ingress traffic set -n "$APP" -g "$RG" --revision-weight "${WEIGHTS[@]}" -o none

echo "==> Draining blue for 30 s (graceful shutdown), then deactivating"
sleep 30
for r in $(az containerapp revision list -n "$APP" -g "$RG" --query "[?properties.active].name" -o tsv); do
  if [ "$r" != "$NEW_REV" ]; then
    az containerapp revision deactivate -n "$APP" -g "$RG" --revision "$r" -o none
    echo "    deactivated $r  (rollback: az containerapp revision activate ... && traffic set $r=100)"
  fi
done

az containerapp ingress traffic show -n "$APP" -g "$RG" -o table
echo "==> ${APP} is live on ${NEW_REV}"
