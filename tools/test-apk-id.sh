#!/usr/bin/env bash
# Exercise the ID checks with minimal APKs. No signing key or device required.
set -euo pipefail
cd "$(dirname "$0")/.."
aapt="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/build-tools/34.0.0/aapt"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
check() {
    local id=$1 expected=$2 mode
    printf '<manifest package="%s"/>\n' "$id" > "$work/AndroidManifest.xml"
    "$aapt" package -M "$work/AndroidManifest.xml" -F "$work/$id.apk"
    "$aapt" dump badging "$work/$id.apk" > "$work/badging.txt"
    for mode in preview release; do
        if [[ "$mode" == "$expected" ]]; then
            bash tools/check-apk-id.sh "$mode" < "$work/badging.txt"
        elif bash tools/check-apk-id.sh "$mode" < "$work/badging.txt" 2>/dev/null; then
            echo "Unexpectedly accepted $id for $mode" >&2
            exit 1
        fi
    done
}
check com.pheremsicario.apexrgs release
check com.pheremsicario.apexrgs.debug preview
check com.swordfish.lemuroid neither
check com.swordfish.lemuroid.debug neither
check com.pheremsicario.apexrgs.extra neither
