/*
 * ApexRGS presentation frame cap. GPL-3.0.
 *
 * Caps how often a new frame is presented (Native / 30 / 60) without
 * throttling emulation: the core keeps running at full speed and
 * audio sync is untouched; held presents redraw the last presented
 * frame. Default Native means no behavior change.
 */
#ifndef APEXRGS_FRAME_CAP_H
#define APEXRGS_FRAME_CAP_H

#include <cstdint>

namespace apex {

struct FrameCap {
    int capFps = 0; // 0 = Native (uncapped presentation)
    int64_t lastPresentMs = -1;

    void setCap(int fps) {
        capFps = fps == 30 || fps == 60 ? fps : 0;
        lastPresentMs = -1;
    }

    // True when a new frame may be presented at `nowMs`. A small
    // tolerance keeps a 60 cap from dropping frames on a 60 Hz
    // display whose vsync lands a hair early.
    bool shouldPresent(int64_t nowMs) {
        if (capFps == 0) return true;
        if (lastPresentMs < 0) {
            lastPresentMs = nowMs;
            return true;
        }
        const int64_t intervalMs = 1000 / capFps;
        if (nowMs - lastPresentMs >= intervalMs - 2) {
            lastPresentMs = nowMs;
            return true;
        }
        return false;
    }
};

} // namespace apex

#endif
