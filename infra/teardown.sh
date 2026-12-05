#!/usr/bin/env bash
# Deletes everything created by setup.sh (stops all charges) and purges the soft-deleted Key Vault.
set -euo pipefail
RG="${RG:-rg-luxeretail-flashsale}"
KVS=$(az keyvault list -g "$RG" --query "[].name" -o tsv 2>/dev/null || true)
read -r -p "Delete resource group $RG and everything in it? [y/N] " ok
[ "$ok" = "y" ] || exit 0
az group delete -n "$RG" --yes
for kv in $KVS; do az keyvault purge -n "$kv" -o none || true; done
echo "Deleted. Remember to remove the 'budget-luxeretail' budget if it remains under Cost Management."
