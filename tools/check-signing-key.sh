#!/usr/bin/env bash
# Compare the public signing certificate without exporting private key material.
set -euo pipefail
: "${APEX_KEYSTORE:?Set APEX_KEYSTORE to the extracted release keystore}"
root=$(cd "$(dirname "$0")/.." && pwd)
expected=$(cat "$root/config/apexrgs-release.sha256")
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid certificate pin" >&2; exit 1; }
pass=()
if [[ -n "${APEX_PASSWORD_FILE:-}" ]]; then
    pass=(-storepass:file "$APEX_PASSWORD_FILE")
fi
actual=$(keytool -exportcert -keystore "$APEX_KEYSTORE" -storetype PKCS12 \
    -alias "${APEX_KEY_ALIAS:-apexrgs}" "${pass[@]}" | sha256sum | cut -d' ' -f1)
if [[ "$actual" != "$expected" ]]; then
    echo "Wrong Android signing certificate for ApexRGS." >&2
    exit 1
fi
echo "ApexRGS release certificate verified."
