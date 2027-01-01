# ApexRGS Android build 366 source review

[Build 366](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53078276351) tested PR head `805b07b71b7caf4044135731201d2784d6536602` at the Actions merge commit `0271833e457960ecffc49647706ca97259e72baf`. This review covers the 1.19.1 test APK. Recheck the actual release APK before distribution.

| Item | SHA-256 |
| --- | --- |
| ApexRGS.apk | `794716c0c451f24b71462ff9b18935ee7bd180ec86022c157fd733ea048ce46d` |
| Build provenance ZIP | `0f489764bb5d0a50dbb81bda75b7721f05f12b58da5cffea1737b810f4204ee3` |
| Native compatibility ZIP | `8be9a9728366c1bdfc493adb977e0e5a7f9bc72c0b59d79ac64291b636be28ac` |

Both downloaded reports matched their GitHub digests and identified the same APK. Their native lists agree. All 69 core files across 19 projects match the [inventory](core-provenance.json) by path, ABI and hash. The report records 34 license files and zero ROM-like paths flagged by the scanner. The app, patched LibretroDroid and libchdr snapshots passed their hash checks.

## What remains unverified

For each project, we checked the license blob in its candidate Git tree and verified the [45 build and configuration files](build-366-recipes.csv) against the tree by Git blob ID. The candidate projects reference [86 submodule paths](build-366-submodules.csv), including optional and non-Android components. These are repository references. Confirm which ones were used and check nested dependencies before release.

All 19 candidate CI files reference the external `libretro-infrastructure/ci-templates` project without a fixed revision. PPSSPP, Dolphin and Flycast reference the Android CMake template. The other 16 reference the Android JNI template. The Android binaries record three NDK generations. A checkout alone cannot establish the historical template, toolchain image, local patches, build flags or source of the distributed files. DOSBox Pure and Beetle Cygne have only version markers.

Obtain records tied to the exact hashes or replace the binaries with reviewed builds from source. Retain the full dependency sources, build scripts, patches and notices. Review the [restricted components and assets](BUILD-360-REVIEW.md), then test recipient access to the matching sources. The candidate links do not clear any of the five distribution checks.
