# Apexroid Release Checklist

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
- [ ] versionCode/versionName bumped in lemuroid-app/build.gradle.kts
- [ ] App label shows Apexroid (debug: ApexroidDebug)
- [ ] Signed with the release keystore (never commit a new keystore/password)
- [ ] APK installs over the previous version without data loss
- [ ] Release notes list user-facing changes only
