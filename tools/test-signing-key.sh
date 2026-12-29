#!/usr/bin/env bash
# Prove possession of the signing key using an empty, local Android test package.
# Never signs a supplied APK or writes a release artifact.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
bash tools/check-signing-key.sh
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/build-tools/34.0.0"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
printf '%s\n' '<manifest package="local.apexrgs.keycheck"/>' > "$work/AndroidManifest.xml"
"$sdk/aapt" package -M "$work/AndroidManifest.xml" -F "$work/probe.apk"
pass=()
if [[ -n "${APEX_PASSWORD_FILE:-}" ]]; then
    pass=(--ks-pass "file:$APEX_PASSWORD_FILE")
fi
"$sdk/apksigner" sign --min-sdk-version 23 --ks "$APEX_KEYSTORE" \
    --ks-key-alias "${APEX_KEY_ALIAS:-apexrgs}" "${pass[@]}" --out "$work/signed.apk" "$work/probe.apk"
cert=$("$sdk/apksigner" verify --min-sdk-version 23 --print-certs --verbose "$work/signed.apk")
actual=$(sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' <<< "$cert")
[[ "$actual" == "$(cat config/apexrgs-release.sha256)" ]] || { echo "Unexpected signing identity" >&2; exit 1; }
for scheme in 1 2 3; do
    grep -Eq "^Verified using v$scheme scheme .*: true$" <<< "$cert" || {
        echo "Signing check failed for APK scheme v$scheme" >&2
        exit 1
    }
done
echo "Verified APK signatures v1, v2 and v3 with the ApexRGS release identity."
