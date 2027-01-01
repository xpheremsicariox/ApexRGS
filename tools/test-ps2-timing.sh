#!/usr/bin/env bash
# Run after prepare-libretrodroid.py, or point at a separately prepared checkout.
set -euo pipefail
cd "$(dirname "$0")/.."
cpp="${1:-third_party/libretrodroid}/libretrodroid/src/main/cpp"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/android"
# Host tests exercise the real frame scheduler and omit only Android logging.
printf '#define __android_log_print(...) ((void)0)\n' > "$tmp/android/log.h"
"${CXX:-c++}" -std=c++17 -I"$cpp" -I"$tmp" tools/test-ps2-timing.cpp "$cpp/fpssync.cpp" -o "$tmp/ps2-timing"
"$tmp/ps2-timing"
echo "PS2 timing checks passed"
