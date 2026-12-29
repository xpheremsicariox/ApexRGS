# ApexRGS Release Checklist

## Regression (before any release APK)
- [ ] CI green on the release commit (assemble + ktlint + unit tests)
- [ ] Install APK on a budget phone (4 GB RAM class), cold start clean
- [ ] Scan ROM folder, launch one game per core family (NES/GBA/PSP/PSX)
- [ ] Frame pacing: 60 Hz surface, no stutter in a scrolling scene
- [ ] Audio: no crackling with low-latency on and off
- [ ] Input: touch + gamepad, Back behavior correct
- [ ] Per-game profile overrides per-system; inherit falls back
- [ ] Battery saver / warm device caps quality, never raises it
- [ ] Crash recovery: bad ROM fails gracefully, app stays alive
- [ ] Save/load state, quick save, cloud sync untouched

## Release APK
- [ ] versionCode/versionName bumped in apex-app/build.gradle.kts
- [ ] App label shows ApexRGS on both variants. Verify the release APK has no debuggable flag.
- [ ] Sign offline with the release keystore using [the pack instructions](docs/RELEASE-PACK.md)
- [ ] APK updates the previous release signed with the same key. Back up test installs separately.
- [ ] Release notes list user-facing changes only
