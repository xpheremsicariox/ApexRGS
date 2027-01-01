// Host test for the presentation frame cap logic. GPL-3.0.
#include "frame-cap.h"

#include <cassert>
#include <cstdio>

int main() {
    apex::FrameCap cap;
    // Native: everything presents.
    for (int64_t t = 0; t < 1000; t += 8) assert(cap.shouldPresent(t));
    // Invalid values fall back to Native.
    cap.setCap(45);
    assert(cap.capFps == 0);
    assert(cap.shouldPresent(0));
    // 30 cap on a 60 Hz cadence: present every other frame.
    cap.setCap(30);
    assert(cap.shouldPresent(0));
    assert(!cap.shouldPresent(16));
    assert(cap.shouldPresent(33));
    assert(!cap.shouldPresent(49));
    assert(cap.shouldPresent(66));
    // 60 cap on a 60 Hz cadence: nothing dropped.
    cap.setCap(60);
    for (int64_t t = 0; t < 1000; t += 16) assert(cap.shouldPresent(t));
    // 60 cap on a 120 Hz cadence: every other frame held.
    cap.setCap(60);
    assert(cap.shouldPresent(0));
    assert(!cap.shouldPresent(8));
    assert(cap.shouldPresent(16));
    assert(!cap.shouldPresent(24));
    assert(cap.shouldPresent(33));
    // Changing cap resets pacing so the next frame presents at once.
    cap.setCap(30);
    assert(cap.shouldPresent(40));
    std::printf("frame cap checks passed\n");
    return 0;
}
