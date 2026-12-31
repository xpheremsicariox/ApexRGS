# ApexRGS Release Checklist

## Regression (before any release APK)
- [ ] CI green on the release commit (assemble + ktlint + unit tests)
- [ ] Install APK on a budget phone (4 GB RAM class), cold start clean
- [ ] Scan ROM folder, launch one game per core family (NES/GBA/PSP/PSX)
- [ ] Tap ARMSX2 below Rescan. Long-press a PS2 game to check both card slots. In Play → PS2 memory cards, verify Cancel keeps the game open and Quit and manage cards opens the same slots. Verify ordinary Quit returns to the library.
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
- [ ] Confirm the release ID is `com.pheremsicario.apexrgs` and the test ID adds `.debug`. Check Settings → About ApexRGS.
- [ ] Install alongside the legacy build. Verify separate storage, folder access, game shortcuts, save transfer and PS2 card restore using docs/INSTALL.txt.
- [ ] For updates within the new release ID, verify the same signing key, a higher version code and retained data.
- [ ] Release notes list user-facing changes only
