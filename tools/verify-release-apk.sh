#!/usr/bin/env bash
# Verify a signed Android candidate without access to the private signing key.
set -euo pipefail
die() { echo "$*" >&2; exit 1; }
[[ $# == 1 || $# == 2 ]] || die "Usage: bash tools/verify-release-apk.sh APK [PREVIOUS_RELEASE_APK]"
root=$(cd "$(dirname "$0")/.." && pwd)
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/build-tools/34.0.0"
expected=$(cat "$root/config/apexrgs-release.sha256")
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || die "Invalid certificate pin"
[[ -x "$sdk/aapt" && -x "$sdk/apksigner" && -x "$sdk/zipalign" ]] || die "Install Android build-tools 34.0.0"

verify_candidate() {
    local apk=$1 info cert actual scheme code
    info=$("$sdk/aapt" dump badging "$apk") || die "Cannot inspect Android package"
    grep -q "^package: name='com\.swordfish\.lemuroid' " <<< "$info" || die "Unexpected Android package"
    grep -Fxq "application-label:'ApexRGS'" <<< "$info" || die "Unexpected launcher label"
    if grep -q '^application-debuggable' <<< "$info"; then die "Debuggable APK rejected"; fi
    code=$(sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p" <<< "$info")
    [[ "$code" =~ ^[1-9][0-9]{0,9}$ ]] || die "Invalid Android version code"

    "$sdk/zipalign" -c -p 4 "$apk" >/dev/null || die "APK alignment check failed"
    cert=$("$sdk/apksigner" verify --verbose --print-certs "$apk") || die "Invalid APK signature"
    if grep -Eiq 'CN=Android Debug|ce3ebf1d972c09583470e184d9b86edd20eb4679fedc632d31ac9f58e8741fc8' <<< "$cert"; then
        die "Cannot use the development certificate for releases"
    fi
    grep -Fxq 'Number of signers: 1' <<< "$cert" || die "Expected a single release signer"
    actual=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<< "$cert")
    [[ "$actual" == "$expected" ]] || die "Wrong signing key for ApexRGS"
    for scheme in 1 2 3; do
        grep -Eq "^Verified using v$scheme scheme .*: true$" <<< "$cert" ||
            die "APK signature v$scheme missing or invalid"
    done
    printf '%s\n' "$code"
}

code=$(verify_candidate "$1")
if [[ $# == 2 ]]; then
    previous=$(verify_candidate "$2")
    (( code > previous )) || die "Update version code $code must exceed $previous"
fi
echo "Verified ApexRGS version code $code, APK alignment and signatures v1, v2 and v3."
echo "Certificate SHA-256: $expected"
sha256sum "$1"
