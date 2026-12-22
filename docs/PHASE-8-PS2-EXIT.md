# Phase 8 — PS2 unexpected return to library

User reported PS2 games load but return directly to the library at gameplay
start on Phase 7 build #59. No crash report appeared. Existing reporting
ignored all exit reasons except four and silently stopped after three short
polls, or when in-memory launch timestamp was unavailable. This does not
identify the actual PS2 crash cause.

Changes: persist a private launch timestamp and latest native stage, report
every canceled game activity result (even if Android has no exit history),
poll for up to three seconds, include exit reason, status, memory counters
and native stack when available, show a copyable report on the UI thread.
No ROM paths, names, saves or game contents are collected by the breadcrumbs.
No external upload. Normal successful exit remains unchanged.

Test on device: launch same PS2 title, wait for return, copy crash report
and compare stage/Android exit reason. If the report remains absent, inspect
activity-result delivery and process lifecycle; diagnostic changes alone do
not fix Play! gameplay.

## Phase 8.1 — independent report recovery

The user retested after the crash-report update; PS2 still returned to the library with no report. Add Settings > About ApexRGS > Last game diagnostics, reading the persisted stage and recent Android game-process exit history directly. The last launch timestamp survives normal activity-result cleanup. Record explicit activity/service outcomes separately from native startup stages. No crash screen or activity callback is required to access the manual report. The PS2 root cause remains unconfirmed; do not change rendering defaults blindly.

## Phase 8.2 — native startup isolation

User report from Moto g (2026), Android 16, arm64: exit reason 2 (signaled),
status 11 (SIGSEGV), last stage video=4 audio=2970 probe=1, after 9 seconds.
The report confirms a native crash but has no faulting stack. Upstream Play!
Android libretro crash reports include https://github.com/jpd002/Play-/issues/1278
and https://github.com/jpd002/Play-/issues/1467; those do not establish the
same root cause for this build.

- Serialize JNI variable snapshots/updates and controller calls against native
  frame execution to avoid invalidating core option string storage mid-frame.
  This protects callers that use LibretroDroid's core lock; it does not prove
  all upstream asynchronous callback implementations are race-free.
- PS2 only: no multi-frame catch-up bursts, wait for shared GL producer and
  consumer even when the core skips a video callback, stable audio buffer.
- Attempt Android's trace stream for signaled SIGSEGV as well as native-crash
  classification. Android may not expose a tombstone for a signaled exit.
- No new core binary, BIOS requirements, save changes or console removal.
  Performance and crash outcome must be tested; this is a targeted isolation
  patch, not a verified gameplay repair. If the same failure persists, collect
  the native backtrace via adb logcat -b crash, or compare against standalone
  Play! with the same game before changing more frontend settings.
