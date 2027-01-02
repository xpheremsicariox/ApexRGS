# ApexRGS Android packages

## Install the Android release

Use [GitHub Releases](https://github.com/xpheremsicariox/ApexRGS/releases/latest) for the signed APK. See [installation and save transfers](INSTALL.txt). For 1.19.2, the app is **ApexRGS-1.19.2-PR65.apk**. Check the downloaded files against **SHA256SUMS.txt**.

## Building from the 1.19.2 tag

The source at tag `v1.19.2` predates the retirement of build 318. To build that exact checkout, download [the signed APK](https://github.com/xpheremsicariox/ApexRGS/releases/download/v1.19.2/ApexRGS-1.19.2-PR65.apk) into the project root. Run these commands before the native preparation steps. This uses only the pinned ARM64 GameCube and Dreamcast files.

```sh
set -e
apk=ApexRGS-1.19.2-PR65.apk
echo "8b13480efe84bd4512ec0665b2776a162e4c33a87854ef823ee51fc287401e15  $apk" | sha256sum -c -
mkdir -p apex-app/src/main/jniLibs/arm64-v8a apex-app/src/main/assets
for core in dolphin flycast; do
    file="lib${core}_libretro_android.so"
    unzip -p "$apk" "lib/arm64-v8a/$file" > "apex-app/src/main/jniLibs/arm64-v8a/$file"
done
unzip -p "$apk" assets/dolphin-sys.zip > apex-app/src/main/assets/dolphin-sys.zip
python3 tools/prepare-dolphin.py
```

The current build script retrieves the same files automatically. Set `APEX_BUILD_APK` to the signed 1.19.2 APK to build offline.

## Developer builds

The Checkstyle workflow runs unit tests and builds the debug variant. It has a separate app ID ending in `.debug` and separate storage. A passing test run does not publish an Android update. Use the [signing procedure below](#prepare-a-production-pack) for public downloads.

## Prepare an unsigned candidate

The **Prepare unsigned Android candidate** workflow builds the release variant without a private key. It checks the package ID, debug flag, notices and native inputs. The one-day artifact contains the unsigned APK, R8 mapping, hashes and source records. Anyone with artifact access can read it. Keep signing credentials outside GitHub. Verify the commit, artifact digest and APK hash against the build record before using it. Do not install an unsigned APK.

## Prepare a production pack

Use a clean checkout of the intended commit on a trusted Linux machine. Follow [the release checklist](../RELEASE-CHECKLIST.md). The optional **Check Android release files** workflow validates notices and binary pins. Packaging and signing work independently of historical source verification. Publishing is manual. See the [distribution notes](LICENSE-COMPLIANCE.md) for license terms and source access.

Use JDK 17, set ANDROID_HOME, and install the SDK, NDK and CMake versions from [Checkstyle](../.github/workflows/checkstyle.yml). Run from the repository root.

```sh
set -e
git submodule update --init --recursive
python3 tools/prepare-libretrodroid.py
python3 tools/prepare-chd.py
python3 tools/prepare-dolphin.py
./gradlew ktlintCheck :apex-shared:testDebugUnitTest :apex-app:testFreeBundleDebugUnitTest
./gradlew :apex-app:assembleFreeBundleRelease
export APEX_KEYSTORE=/absolute/path/outside/checkout/ApexRGS-release.p12
export APEX_KEY_ALIAS=apexrgs
# For subsequent updates, set APEX_PREVIOUS_RELEASE to the last production APK.
bash tools/pack-apk.sh release apex-app/build/outputs/apk/freeBundle/release/*-unsigned.apk dist
```

## Restore and check the signing key

Extract the private backup outside the checkout and set `APEX_KEYSTORE` as above. Run `bash tools/check-signing-key.sh` independently to compare the public certificate against `config/apexrgs-release.sha256`. Run `bash tools/test-signing-key.sh` to verify that the restored key can sign a locally generated empty test package for Android 6 and newer. The check verifies v1, v2 and v3 signatures and deletes the test package on exit. It creates no distributable APK. The packaging script checks that fingerprint both before signing and on the signed APK. The certificate identifies this app for Android updates. It does not grant redistribution rights.

The tools prompt for the password. For unattended use, `APEX_PASSWORD_FILE` can point to a private password file outside the checkout. Never pass the password itself on the command line or store it in source control. Keep the keystore and its backup outside the repository. Use the same certificate for updates. The script checks the package, label, signature and native binaries and creates the versioned ZIP in dist. Keep the native report, provenance snapshots and R8 mapping with the build record. Arrange complete corresponding source access separately.

The release ID is `com.pheremsicario.apexrgs`. The test ID is `com.pheremsicario.apexrgs.debug`. Both install independently of older builds that used Lemuroid’s ID. Follow the [transfer steps](INSTALL.txt) and verify saves before removing an older installation.

For the first release under this ID, leave `APEX_PREVIOUS_RELEASE` unset. For future updates, supply the preceding signed release with this same ID. Test both a fresh install and an update on a spare device when an earlier release exists.


## Verify a signed APK without the private key

Use Android build-tools 34.0.0 with ANDROID_HOME set. Run the first command for an initial install or the second for an update.

```sh
bash tools/verify-release-apk.sh ApexRGS.apk
bash tools/verify-release-apk.sh ApexRGS.apk previous/ApexRGS.apk
```

The check requires the production package ID, ApexRGS label, alignment, a non-debuggable manifest, one pinned signing certificate and valid v1, v2 and v3 signatures. For updates it verifies both APKs and requires an increasing version code. Test startup, saves and upgrades on a device before distribution. The verifier rejects test builds and legacy package IDs as update baselines.
