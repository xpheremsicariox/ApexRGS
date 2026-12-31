#!/usr/bin/env bash
# Read aapt dump badging from stdin. Pin the ID independently of the Gradle build.
set -euo pipefail
expected=com.pheremsicario.apexrgs
case "${1:-}" in
    preview) expected+=.debug ;;
    release) ;;
    *) echo "Usage: bash tools/check-apk-id.sh preview|release < badging.txt" >&2; exit 2 ;;
esac
actual=$(sed -n "s/^package: name='\([^']*\)' .*/\1/p")
if [[ "$actual" != "$expected" ]]; then
    echo "Expected Android package $expected, found ${actual:-no package}" >&2
    exit 1
fi
