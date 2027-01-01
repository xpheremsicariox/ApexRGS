// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <oboe/FifoBuffer.h>
#include "resamplers/linearresampler.h"

namespace libretrodroid {

// Only the output callback advances the reader. Mute, speed and route changes
// mark the end of the old audio without throwing away new samples on resume.
class GameAudio {
public:
    inline static std::atomic<bool> boost{false};
    // Frontend volume, percent 0-100. Live: the callback reads it
    // every render, so the menu slider applies without a restart.
    inline static std::atomic<int> volumePercent{100};

    // Set before starting the stream. Only the callback changes the reserve.
    void enablePs2Buffering() { ps2 = true; }

    double targetFraction() const { return extraReserve ? 0.375 : 0.25; }

    void reset(oboe::FifoBuffer &fifo) {
        discardThrough.store(fifo.getWriteCounter());
        resetPending.store(true);
    }

    bool begin(oboe::FifoBuffer &fifo) {
        if (!resetPending.exchange(false)) return false;
        const auto mark = discardThrough.load();
        if (mark > fifo.getReadCounter()) fifo.setReadCounter(mark);
        priming = true;
        extraReserve = false;
        last[0] = last[1] = 0;
        return true;
    }

    // The FIFO counts individual 16-bit samples. All other lengths are stereo frames.
    void render(oboe::FifoBuffer &fifo, LinearResampler &resampler, int16_t *scratch,
                int requested, int16_t *output, int frames, int outputRate, bool normalSpeed) {
        if (frames <= 0) return;
        const int capacity = static_cast<int>(fifo.getBufferCapacityInFrames() / 2);
        const int available = static_cast<int>(fifo.getFullFramesAvailable() / 2);
        const int target = std::max(requested, static_cast<int>(capacity * targetFraction()));
        const bool waiting = priming && normalSpeed && available < target;
        bool fadeIn = priming;
        if (normalSpeed && available > capacity * 3 / 4 && available > target) {
            // A burst after a stall should not leave the soundtrack several frames behind.
            fifo.setReadCounter(fifo.getReadCounter() + 2 * (available - target));
            fadeIn = true;
        }
        const int received = waiting || requested <= 0 ? 0 : fifo.read(scratch, requested * 2) / 2;
        const int played = received > 0
            ? static_cast<int>(static_cast<int64_t>(frames) * received / requested) : 0;
        if (played > 0) {
            resampler.resample(scratch, received, output, played);
            if (boost.load(std::memory_order_relaxed)) {
                for (int i = 0; i < played * 2; ++i) output[i] = amplify(output[i]);
            }
            const int volume = std::clamp(volumePercent.load(std::memory_order_relaxed), 0, 100);
            if (volume != 100) {
                for (int i = 0; i < played * 2; ++i)
                    output[i] = static_cast<int16_t>(output[i] * volume / 100);
            }
            if (fadeIn) ramp(output, std::min(played, std::max(1, outputRate / 500)));
            last[0] = output[played * 2 - 2];
            last[1] = output[played * 2 - 1];
        }
        // ARMSX2 can deliver cutscene audio in bursts. After a real underrun,
        // reserve one extra video frame (half in low latency mode) until reset.
        if (ps2 && normalSpeed && !priming && requested > 0 && played < frames)
            extraReserve = true;
        priming = played < frames;
        if (priming) {
            auto *tail = output + played * 2;
            std::fill_n(tail, (frames - played) * 2, int16_t(0));
            ramp(tail, std::min(frames - played, std::max(1, outputRate / 500)));
            last[0] = last[1] = 0;
        }
    }

private:
    // Add gain to quiet passages and compress peaks without integer wrap or hard clipping.
    static int16_t amplify(int sample) {
        const int magnitude = sample < 0 ? -sample : sample;
        const int value = magnitude <= 16384 ? magnitude * 3 / 2 : 16384 + magnitude / 2;
        return static_cast<int16_t>(sample < 0 ? -value : value);
    }

    void ramp(int16_t *samples, int length) const {
        for (int i = 0; i < length; ++i) {
            for (int c = 0; c < 2; ++c) {
                auto &s = samples[2 * i + c];
                s = static_cast<int16_t>(last[c] + (s - last[c]) * (i + 1) / length);
            }
        }
    }

    std::atomic<uint64_t> discardThrough{0};
    std::atomic<bool> resetPending{false};
    bool priming = true;
    bool ps2 = false;
    bool extraReserve = false;
    int16_t last[2]{};
};

} // namespace libretrodroid
