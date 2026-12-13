#!/usr/bin/env bash
# FinOps rule 3 helper: safely tears down lab/flash-sale resources to stop ongoing charges,
# purges soft-deleted Key Vaults, and reminds operators to review remaining budgets.
# Usage:
#   bash infra/teardown.sh          # interactive confirmation prompt [y/N]
#   bash infra/teardown.sh --yes    # non-interactive confirmation for automated cleanup scripts

set -euo pipefail
RG="${RG:-rg-luxeretail-flashsale}"
AUTO_YES="${1:-}"
KVS=$(az keyvault list -g "$RG" --query "[].name" -o tsv 2>/dev/null || true)

if [[ "$AUTO_YES" != "--yes" ]]; then
  read -r -p "Delete resource group $RG and everything in it? [y/N] " ok
  [[ "$ok" == "y" || "$ok" == "Y" ]] || exit 0
fi

echo "[FinOps] Deleting resource group '$RG' and associated resources..."
az group delete -n "$RG" --yes --no-wait 2>/dev/null || az group delete -n "$RG" --yes

for kv in $KVS; do
  echo "[FinOps] Purging soft-deleted Key Vault '$kv'..."
  az keyvault purge -n "$kv" -o none || true
done

echo "Deleted. Remember to review and remove the 'budget-luxeretail' budget if it remains under Cost Management."
