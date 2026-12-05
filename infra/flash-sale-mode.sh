#!/usr/bin/env bash
# FinOps rule 1 helper: pre-warm before the sale, scale to zero after it.
#   bash infra/flash-sale-mode.sh on    # min 2 / max 30 replicas per service, DB running
#   bash infra/flash-sale-mode.sh off   # min 0 / max 10 replicas, DB stopped (pay only for storage)
# Each change rolls out as a new revision through the same blue/green script (no downtime).
set -euo pipefail
MODE="${1:?usage: flash-sale-mode.sh on|off}"
RG="${RG:-rg-luxeretail-flashsale}"
PG=$(az postgres flexible-server list -g "$RG" --query "[0].name" -o tsv)
STAMP=$(date +%m%d%H%M)
DIR="$(dirname "$0")"

case "$MODE" in
  on)
    az postgres flexible-server start -g "$RG" -n "$PG" -o none 2>/dev/null || true
    for app in inventory-service order-service; do
      bash "$DIR/deploy-bluegreen.sh" "$RG" "$app" "sale-on-$STAMP" --min-replicas 2 --max-replicas 30
    done ;;
  off)
    for app in inventory-service order-service; do
      bash "$DIR/deploy-bluegreen.sh" "$RG" "$app" "sale-off-$STAMP" --min-replicas 0 --max-replicas 10
    done
    az postgres flexible-server stop -g "$RG" -n "$PG" -o none || true
    echo "Note: Azure restarts a stopped Flexible Server automatically after 7 days." ;;
  *) echo "usage: flash-sale-mode.sh on|off"; exit 1 ;;
esac
