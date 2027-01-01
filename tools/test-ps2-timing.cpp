// SPDX-License-Identifier: GPL-3.0-or-later
// Run against the patched frontend. No engine, BIOS or game is required.
#include "fpssync.h"
#include <cassert>
#include <cmath>
#include <initializer_list>
#include <limits>

using namespace libretrodroid;
using namespace std::chrono;

static void simulate(int displayHz, double gameHz) {
    FPSSync sync(59.94, displayHz);
    assert(sync.setPs2Timing(gameHz, 48000));
    assert(sync.getTimeStretchFactor() == 1.0);
    int ticks = 0;
    const auto start = TimePoint{};
    assert(sync.advanceVsync(start) == 1);  // First frame starts the clock.
    for (int i = 1; i <= displayHz * 30; i++) {
        // Simulate a late draw every second during a cutscene.
        if (i % displayHz == 7 && displayHz >= 60) continue;
        const auto time = start + nanoseconds(i * 1000000000LL / displayHz);
        const auto due = sync.advanceVsync(time);
        assert(due <= 2);
        ticks += due;
    }
    // Within one emulation tick of 30 seconds of 48 kHz audio.
    assert(std::abs(ticks - gameHz * 30) <= 1.0);
}

int main() {
    for (int hz : {30, 60, 90, 120}) {
        simulate(hz, 50);
        simulate(hz, 59.94);
        simulate(hz, 29.97);
    }
    FPSSync sync(59.94, 60);
    auto now = TimePoint{};
    assert(sync.setPs2Timing(59.94, 48000));
    assert(sync.advanceVsync(now) == 1);
    assert(sync.advanceVsync(now += microseconds(33367)) == 2);
    // A mode change must retain phase and must not create an extra tick.
    assert(sync.setPs2Timing(50, 48000));
    assert(sync.advanceVsync(now += milliseconds(16)) == 0);
    assert(sync.setPs2Timing(50, 48000));
    assert(sync.advanceVsync(now += milliseconds(4)) == 1);
    assert(!sync.setPs2Timing(59.94, 44100));
    assert(!sync.setPs2Timing(0, 48000));
    assert(!sync.setPs2Timing(std::numeric_limits<double>::quiet_NaN(), 48000));
    assert(sync.advanceVsync(now += milliseconds(16)) == 0);
    assert(sync.advanceVsync(now += milliseconds(4)) == 1);
    assert(sync.setPs2Timing(59.94, 48000));
    assert(sync.advanceVsync(now += milliseconds(16)) == 1);
    assert(sync.advanceVsync(now += seconds(2)) == 2);
    assert(sync.advanceVsync(now) == 0);
    sync.reset();
    assert(sync.advanceVsync(now += seconds(3)) == 1);

    // Other cores keep their existing display-linked behavior.
    FPSSync other(59.94, 60);
    assert(other.advanceFrames() == 1 && other.advanceFrames() == 1);
    assert(std::abs(other.getTimeStretchFactor() - 59.94 / 60) < 1e-8);
}
