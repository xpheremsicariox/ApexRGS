#!/usr/bin/env bash
# Package the tested preview, or sign a non-debuggable release offline.
set -euo pipefail
cd "$(dirname "$0")/.."
die() { echo "$*" >&2; exit 1; }
[[ $# == 3 ]] || die "Usage: bash tools/pack-apk.sh preview|release APK OUTPUT_DIRECTORY"
mode=$1
case "$mode" in
    preview) package=com.swordfish.lemuroid.debug ;;
    release)
        python3 tools/record-provenance.py --check-release
        package=com.swordfish.lemuroid
        APEX_KEY_ALIAS=${APEX_KEY_ALIAS:-apexrgs}
        : "${APEX_KEYSTORE:?Set the path to your release keystore}"
        ;;
    *) die "Unknown pack type" ;;
esac
apk=$(realpath "$2")
mkdir -p "$3"
out=$(realpath "$3")
tools="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/build-tools/34.0.0"
[[ -x "$tools/aapt" && -x "$tools/apksigner" ]] || die "Install Android build-tools 34.0.0"
info=$("$tools/aapt" dump badging "$apk")
grep -Fq "package: name='$package'" <<< "$info" || die "Unexpected package"
grep -Fq "application-label:'ApexRGS'" <<< "$info" || die "Unexpected launcher label"
version=$(sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p" <<< "$info")
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "Unexpected version"
if [[ "$mode" == release ]] && grep -q '^application-debuggable' <<< "$info"; then
    die "Cannot sign a debuggable release"
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
bundle="$out/ApexRGS-$version-$mode.zip"
[[ ! -e "$bundle" ]] || die "Pack already exists: $bundle"
unzip -tq "$apk" assets/licenses/NOTICE.txt assets/dolphin-sys.zip lib/arm64-v8a/libapexchd.so
unzip -Z1 "$apk" > "$work/files"
if grep -Ei '/lib(armsx2|apexps2|pcsx2|play)_libretro_android\.so$|\.(iso|chd|bios)$|/(scph[^/]*|ps2-[^/]*)\.bin$' "$work/files"; then
    die "Unexpected PS2 engine, firmware or game in APK"
fi
python3 tools/verify-notices.py "$apk"
dest="$work/ApexRGS.apk"
if [[ "$mode" == release ]]; then
    python3 tools/audit-native.py "$apk" --output "$work/unsigned-native.json"
    python3 tools/record-provenance.py --apk "$apk" --native-report "$work/unsigned-native.json" \
        --output "$work/unsigned-sources"
    bash tools/check-signing-key.sh
    "$tools/zipalign" -p 4 "$apk" "$work/aligned.apk"
    pass=()
    if [[ -n "${APEX_PASSWORD_FILE:-}" ]]; then
        pass=(--ks-pass "file:$APEX_PASSWORD_FILE")
    fi
    "$tools/apksigner" sign "${pass[@]}" --ks "$APEX_KEYSTORE" --ks-key-alias "$APEX_KEY_ALIAS" \
        --out "$dest" "$work/aligned.apk"
else
    cp "$apk" "$dest"
fi
cert=$("$tools/apksigner" verify --print-certs "$dest")
if [[ "$mode" == release ]]; then
    if grep -Eiq 'CN=Android Debug|ce3ebf1d972c09583470e184d9b86edd20eb4679fedc632d31ac9f58e8741fc8' <<< "$cert"; then
        die "Cannot use the development certificate for releases"
    fi
    expected=$(cat config/apexrgs-release.sha256)
    actual=$(sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' <<< "$cert")
    [[ "$actual" == "$expected" ]] || die "Unexpected APK signing certificate"
    python3 tools/audit-native.py "$dest" --output "$out/native-compatibility.json"
    python3 tools/record-provenance.py --apk "$dest" --native-report "$out/native-compatibility.json" \
        --output "$out/build-provenance"
fi
cp COPYING NOTICE.md docs/RELEASE-NOTES.md "$work/"
mkdir "$work/licenses"
cp apex-app/src/main/assets/licenses/*.txt "$work/licenses/"
{
    echo "ApexRGS $version ($mode)"
    if [[ "$mode" == preview ]]; then
        echo "Development build for testing only. Keep your existing test install to retain saves."
    else
        echo "This is a separate installation from the preview. Back up and transfer saves before uninstalling anything."
    fi
    cat docs/INSTALL.txt
} > "$work/INSTALL.txt"
(
    cd "$work"
    files=(ApexRGS.apk INSTALL.txt RELEASE-NOTES.md NOTICE.md COPYING licenses/*.txt)
    sha256sum "${files[@]}" > SHA256SUMS
    zip -q -0 "$bundle" "${files[@]}" SHA256SUMS
    unzip -tq "$bundle"
)
echo "Created $bundle"
