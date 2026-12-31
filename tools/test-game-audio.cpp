// Host test after tools/prepare-libretrodroid.py. Use the same Oboe FIFO and resampler as Android.
// d=third_party/libretrodroid/libretrodroid/src/main/cpp
// c++ -std=c++17 -I$d -I$d/oboe/include -I$d/oboe/src tools/test-game-audio.cpp $d/oboe/src/fifo/*.cpp $d/resamplers/linearresampler.cpp -o /tmp/test-game-audio
#include "game-audio.h"
#include <cassert>

using namespace libretrodroid;

int main() {
    oboe::FifoBuffer fifo(2, 12800); // 8 video frames at 48 kHz, 60 Hz
    GameAudio audio;
    LinearResampler resampler;
    int16_t scratch[12800], out[384];
    auto push = [&](int frames, int16_t left, int16_t right) {
        for (int i = 0; i < frames; ++i) {
            const int16_t stereo[] = {left, right};
            assert(fifo.write(stereo, 2) == 2);
        }
    };
    auto play = [&](int requested = 192, bool normal = true) {
        audio.begin(fifo);
        audio.render(fifo, resampler, scratch, requested, out, 192, 48000, normal);
    };
    auto silent = [&] { return std::all_of(out, out + 384, [](int16_t s) { return s == 0; }); };

    play();
    assert(silent());
    push(800, 10000, -8000);
    play();
    assert(silent() && fifo.getFullFramesAvailable() == 1600);
    push(800, 10000, -8000);
    play();
    assert(out[0] > 0 && out[0] < 200 && out[382] == 10000 && out[383] == -8000);
    for (int i = 0; i < 7; ++i) play();
    // A partial callback plays 64 real frames, then fades to silence.
    play();
    assert(out[126] == 10000 && out[128] > 9000 && out[382] == 0);
    play();
    assert(silent());

    // Discard pre-mute samples without losing audio produced after resume.
    push(1600, 101, 202);
    audio.reset(fifo);
    push(1600, -4000, 3000);
    play();
    assert(out[382] == -4000 && out[383] == 3000);
    GameAudio::boost = true;
    play();
    assert(out[0] == -6000 && out[1] == 4500);
    push(4000, INT16_MIN, INT16_MAX);
    play();
    assert(out[382] == INT16_MIN && out[383] == INT16_MAX);
    assert(fifo.getFullFramesAvailable() == (1600 - 192) * 2);
    GameAudio::boost = false;
    audio.reset(fifo);
    play();
    assert(silent());

    // Accelerated playback should not wait for a full normal-speed buffer.
    push(1536, 1234, 1234);
    play(1536, false);
    assert(out[382] == 1234 && fifo.getFullFramesAvailable() == 0);
    // Non-integral 44.1 -> 48 kHz conversion preserves both channels.
    push(176, 300, -300);
    play(176, false);
    assert(out[0] == 300 && out[383] == -300);
    play(0);
    assert(out[382] == 0);
}
