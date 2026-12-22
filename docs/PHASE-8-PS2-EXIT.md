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
