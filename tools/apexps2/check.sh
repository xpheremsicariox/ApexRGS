#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -f "$work/apexps2.bin" "$work/StarCatch.elf" "$work/StarCatch.iso" "$work/test"; rmdir "$work"' EXIT
core=apex-app/src/main/cpp/apexps2
python3 tools/apexps2/star_catch.py "$work/StarCatch.elf"
cmp examples/ps2/StarCatch.elf "$work/StarCatch.elf"
python3 tools/apexps2/star_catch_iso.py "$work/StarCatch.elf" "$work/StarCatch.iso"
cmp examples/ps2/StarCatch.iso "$work/StarCatch.iso"
"${CXX:-c++}" -std=c++17 -Wall -Wextra -Werror -O1 -g -fno-omit-frame-pointer \
    -fsanitize=address,undefined -fno-sanitize-recover=all -I "$core" \
    "$core/machine.cpp" tools/apexps2/test.cpp -o "$work/test"
"$work/test" "$work/StarCatch.elf" "$work"
