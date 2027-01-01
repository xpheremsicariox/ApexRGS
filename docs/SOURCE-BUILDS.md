# Android core builds from source

The app still loads the original libraries listed in [core-provenance.json](core-provenance.json). These isolated replacement builds let us retain exact inputs going forward. They do not establish the provenance of an older APK or authorize redistribution. No engine, game, BIOS or key is included in the build records. The optional ARMSX2 download has a separate review.

## Rebuild

Use a clean, disposable Linux x86-64 runner without secrets. The builds execute upstream code. Use Ubuntu 24.04, Python 3.12, curl, GNU make, binutils, Git, Ninja, CMake and the Android SDK. Install NDK 28.2.13676358 and 29.0.14206865 under the SDK. Run from the repository root. Use fresh output directories.

```sh
python3 tools/test-source-cores.py
python3 tools/collect-jni-sources.py --cache sources jni-inputs.zip
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  python3 tools/build-source-cores.py --ndk "$ANDROID_HOME/ndk/28.2.13676358" \
    --abi "$abi" --sources sources --output "build-records/jni/$abi" || exit 1
done
for abi in arm64-v8a armeabi-v7a x86; do
  python3 tools/build-cmake-core.py ppsspp "$abi" --sdk "$ANDROID_HOME" \
    --output "build-records/ppsspp/$abi" || exit 1
done
for core in flycast dolphin; do
  python3 tools/build-cmake-core.py "$core" arm64-v8a --sdk "$ANDROID_HOME" \
    --output "build-records/$core/arm64-v8a" || exit 1
done
python3 tools/verify-source-reports.py build-records > comparison.csv
python3 tools/collect-core-notices.py component-notices.zip
```

The JNI archive contains all 16 pinned source tarballs and the build scripts. Extract it and verify SHA256SUMS before building offline with the same NDK. To build one project, pass e.g. `--core handy` to build-source-cores.py. An archive hash change requires review against the upstream tree. The CMake jobs instead fetch the three repositories and their pinned recursive submodules online. Preserve those exact checkouts and any additional inputs before retiring a build environment used for distribution.

## Reading the evidence

- Each JSON record identifies one library, its source, builder hash, compiler, flags and ELF metadata. Android build checks inspect the architecture, required Libretro exports and 16 KiB alignment. They do not execute games.
- The [JNI](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53097101272) and [CMake](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53097052634) workflows upload only reports. Check each artifact against its GitHub digest and unpack each in a separate directory under build-records. The comparison rejects missing or duplicate records and mismatched pins. It also checks the library hash when the file is alongside its report. Reports alone cannot authenticate a binary.
- The [notice index](core-notice-files.csv) covers 119 nonempty upstream documents, including references for other platforms. Each entry records a Git blob ID and SHA-256. The review branch includes five additional offline collections in About. Check compiled dependencies, file headers, recursive modules and asset terms separately.

## Before replacing any library

Keep the original app available during testing. Verify the new build's actual linked dependencies and distribution terms, including [restricted cores](BUILD-360-REVIEW.md). Retain source, build scripts, patches, data and notices for the exact deliverables. Test saves, controls and gameplay on hardware, verify the final APK against its own inventory, and test recipient source downloads. The release checks stay closed until supported by evidence.
