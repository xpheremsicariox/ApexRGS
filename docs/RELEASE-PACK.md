# ApexRGS Android packages

## Test on a phone

After Checkstyle passes, download either **ApexRGS.apk** or the **preview ZIP** from that run. They contain the same signed test build. The ZIP also contains installation instructions, release notes, license information and SHA-256 checksums. Extract the ZIP before installing. On Linux, run `sha256sum -c SHA256SUMS` in the extracted folder to check the files.

The launcher name is ApexRGS for both builds. The test package keeps its existing ID and test certificate to preserve upgrades. Test artifacts on GitHub Actions may be publicly accessible. Signing keys for production stay offline. No workflow publishes a GitHub release.

## Prepare a production pack

Use a clean checkout of the reviewed commit on a trusted Linux machine. Follow [the release checklist](../RELEASE-CHECKLIST.md). The [distribution review](LICENSE-COMPLIANCE.md) is still open. Complete the evidence review before signing. The preflight checks the recorded inventory only.

Use JDK 17, set ANDROID_HOME, and install the SDK, NDK and CMake versions from [Checkstyle](../.github/workflows/checkstyle.yml). Run from the repository root.

```sh
set -e
python3 tools/record-provenance.py --check-release
git submodule update --init --recursive
python3 tools/prepare-libretrodroid.py
python3 tools/prepare-chd.py
python3 tools/prepare-dolphin.py
./gradlew ktlintCheck :apex-shared:testDebugUnitTest :apex-app:testFreeBundleDebugUnitTest
./gradlew :apex-app:assembleFreeBundleRelease
export APEX_KEYSTORE=/absolute/path/outside/checkout/ApexRGS-release.p12
export APEX_KEY_ALIAS=apexrgs
bash tools/pack-apk.sh release apex-app/build/outputs/apk/freeBundle/release/*-unsigned.apk dist
```

## Restore and check the signing key

Extract the private backup outside the checkout and set `APEX_KEYSTORE` as above. Run `bash tools/check-signing-key.sh` independently to compare the public certificate against `config/apexrgs-release.sha256`. Run `bash tools/test-signing-key.sh` to verify that the restored key can sign a locally generated empty test package for Android 6 and newer. The check verifies v1, v2 and v3 signatures and deletes the test package on exit. It creates no distributable APK. The packaging script checks that fingerprint both before signing and on the signed APK. The certificate identifies this app for Android updates. It does not grant redistribution rights.

The tools prompt for the password. For unattended use, `APEX_PASSWORD_FILE` can point to a private password file outside the checkout. Never pass the password itself on the command line or store it in source control. Keep the keystore and its backup outside the repository. Use the same certificate for updates. The script checks the package, label, signature and native binaries and creates the versioned ZIP in dist. Keep the native report, provenance snapshots and R8 mapping with the build record. Arrange complete corresponding source access separately.

The production ID `com.swordfish.lemuroid` is inherited from upstream. It can conflict with a separately signed Lemuroid installation. The test ID ends in `.debug`. Back up and transfer saves before removing either app. Test production installs and updates on a spare device before distribution.
