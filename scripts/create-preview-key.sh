#!/bin/bash
# Creates the key that signs the preview versions, and stores it as a secret of the repository. Run it once,
# on your own computer. Needs keytool (part of every JDK), openssl, and gh with an administrator's login.
set -euo pipefail

folder=${1:-$HOME/pata-de-perro-key}
export GH_REPO=${GH_REPO:-FernandoRodriguezG/irl-android}

for tool in keytool openssl gh; do
  command -v "$tool" > /dev/null || { echo "Install $tool first."; exit 1; }
done
if [ -e "$folder" ]; then
  echo "$folder already exists. Another key would make updates impossible, so this script stops."
  exit 1
fi

umask 077
mkdir -p "$folder"
KEY_PASSWORD=$(openssl rand -hex 24)
export KEY_PASSWORD
printf '%s\n' "$KEY_PASSWORD" > "$folder/password.txt"
# From the environment, because other programs can see command lines.
keytool -genkeypair -keystore "$folder/preview.p12" -storetype PKCS12 -storepass:env KEY_PASSWORD \
  -alias preview -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Pata de Perro Preview"

# The environment gives the key only to workflows on main, and not to those of other branches.
gh api -X PUT "repos/$GH_REPO/environments/preview" --input - > /dev/null << 'JSON'
{"deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true}}
JSON
gh api -X POST "repos/$GH_REPO/environments/preview/deployment-branch-policies" -f name=main > /dev/null
base64 < "$folder/preview.p12" | tr -d '\n' | gh secret set PREVIEW_KEYSTORE --env preview
printf '%s' "$KEY_PASSWORD" | gh secret set PREVIEW_KEYSTORE_PASSWORD --env preview

echo "Done. Keep a copy of $folder in a safe place, and never commit or share it."
