#!/usr/bin/env bash
# FinOps rule 1 helper: pre-warm before the sale, scale to zero after it.
# Usage:
#   bash infra/flash-sale-mode.sh on      # min 2 / max 30 replicas per service, DB running
#   bash infra/flash-sale-mode.sh off     # min 0 / max 10 replicas, DB stopped (pay only for storage)
#   bash infra/flash-sale-mode.sh status  # check current target resource group & PostgreSQL server state
# Each change rolls out as a new revision through the same blue/green script (no downtime).
# Safety note: ensure resource tags (environment, service, owner) and budget alerts are active.

set -euo pipefail
MODE="${1:?usage: flash-sale-mode.sh on|off|status}"
RG="${RG:-rg-luxeretail-flashsale}"
PG=$(az postgres flexible-server list -g "$RG" --query "[0].name" -o tsv)
STAMP=$(date +%m%d%H%M)
DIR="$(dirname "$0")"

case "$MODE" in
  on)
    echo "[FinOps] Pre-warming PostgreSQL server '$PG' and scaling services for flash sale..."
    az postgres flexible-server start -g "$RG" -n "$PG" -o none 2>/dev/null || true
    for app in inventory-service order-service; do
      bash "$DIR/deploy-bluegreen.sh" "$RG" "$app" "sale-on-$STAMP" --min-replicas 2 --max-replicas 30
    done ;;
  off)
    echo "[FinOps] Scaling services down and stopping PostgreSQL server '$PG' for off-peak savings..."
    for app in inventory-service order-service; do
      bash "$DIR/deploy-bluegreen.sh" "$RG" "$app" "sale-off-$STAMP" --min-replicas 0 --max-replicas 10
    done
    az postgres flexible-server stop -g "$RG" -n "$PG" -o none || true
    echo "Note: Azure restarts a stopped Flexible Server automatically after 7 days." ;;
  status)
    echo "Resource Group: $RG"
    echo "PostgreSQL Server: ${PG:-<none found>}"
    if [[ -n "${PG:-}" ]]; then
      az postgres flexible-server show -g "$RG" -n "$PG" --query "{name:name,state:state,sku:sku.name}" -o table 2>/dev/null || true
    fi ;;
  *) echo "usage: flash-sale-mode.sh on|off|status"; exit 1 ;;
esac
