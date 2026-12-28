// SPDX-License-Identifier: GPL-3.0-or-later
// Build against the same frontend boundary used by the Android library.
#include "libretro.cpp"

#include <cassert>
#include <fstream>

namespace {
unsigned frames, polls, batches;
uint16_t buttons;
int16_t axes[2][2];
bool advertised;
std::array<uint32_t, width * height> screen;
uint32_t pixel(unsigned x, unsigned y) { return screen.at(y * width + x); }

void put(std::vector<uint8_t>& data, size_t index, uint32_t value) {
    for (unsigned i = 0; i < 4; ++i) data.at(index + i) = value >> (8*i);
}

void machineTests(const char* path) {
    std::ifstream in(path, std::ios::binary);
    std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(in)), {});
    auto m = std::make_unique<Machine>();
    for (const auto length : {0, 51, 52, 80, 128, 129})
        assert(!m->load({bytes.begin(), bytes.begin() + length}));
    for (const auto index : {0, 4, 16, 20, 24, 28, 36, 40, 44, 56, 60, 68, 72}) {
        auto modified = bytes;
        put(modified, index, 0xffffffff);
        assert(!m->load(modified));
    }
    // Exercise a real branch delay slot, the immutable zero register and a VBlank yield.
    const uint32_t code[] = {
        0x3c081200, // lui t0, 0x1200
        0x10000002, // beq zero,zero, +2
        0x24090032, // addiu t1, zero, 0x32  (delay slot)
        0x240900aa, // skipped
        0x24000055, // addiu zero, zero, 0x55
        0x01204821, // addu t1,t1,zero
        0xfd0900e0, // sd t1,BGCOLOR(t0)
        0x24090008, // addiu t1,zero,8
        0xfd091000, // sd t1,CSR(t0)
        0x8c090001, // unaligned read should stop on the next frame
    };
    for (size_t i = 0; i < std::size(code); ++i) put(bytes, 128 + 4*i, code[i]);
    assert(m->load(bytes));
    m->frame({});
    assert(!m->error() && m->pixels()[0] == 0x320000);
    m->frame({});
    assert(m->error());
    put(bytes, 128, 0x1000ffff); // infinite guest loop
    put(bytes, 132, 0);
    assert(m->load(bytes));
    m->frame({});
    assert(!m->error() && m->pc() == 0x100000);
    put(bytes, 128, 0x3c081000);
    put(bytes, 132, 0x3508a000);
    put(bytes, 136, 0x2409ffff);
    put(bytes, 140, 0xad090010); // invalid GIF DMA source
    put(bytes, 144, 0x24090101);
    put(bytes, 148, 0xad090000);
    assert(m->load(bytes));
    m->frame({});
    assert(m->error());
}

void analogTests() {
    // Star Catch still uses the original digital call. Check both signs,
    // return to center, drift rejection, and D-pad priority.
    axes[0][0] = 22000;
    retro_run();
    assert(pixel(138, 212) != 0x53edce && pixel(183, 212) == 0x53edce);
    axes[0][0] = -22000;
    retro_run();
    assert(pixel(138, 212) == 0x53edce && pixel(183, 212) != 0x53edce);
    axes[0][0] = 0;
    axes[1][0] = 30000;
    retro_run();
    assert(pixel(138, 212) == 0x53edce && pixel(183, 212) != 0x53edce);
    axes[0][0] = -500;
    retro_run();
    assert(pixel(138, 212) == 0x53edce && pixel(136, 212) != 0x53edce);
    axes[0][0] = -30000;
    buttons = 1 << 7;
    retro_run();
    assert(pixel(183, 212) == 0x53edce);

    // A guest reads the raw pad once and displays each 16-bit field in
    // turn through BGCOLOR. Exercise the frontend mapping and syscall together.
    auto probe = program;
    size_t cursor = 128;
    auto emit = [&](uint32_t insn) {
        put(probe, cursor, insn);
        cursor += 4;
    };
    emit(0x3c081200); // lui t0,0x1200
    emit(0x24090008); // addiu t1,zero,8
    emit((0x4151 << 6) | 12);
    emit(0xfd0200e0); // sd v0,BGCOLOR(t0)
    emit(0xfd091000); // sd t1,CSR(t0)
    for (int i = 0; i < 4; ++i) {
        emit(0x306affff); // andi t2,v1,0xffff
        emit(0xfd0a00e0); // sd t2,BGCOLOR(t0)
        emit(0xfd091000); // sd t1,CSR(t0)
        emit(0x00031c3a); // dsrl v1,v1,16
    }
    assert(machine->load(probe));
    buttons = (1 << 14) | (1 << 15); // L3 and R3, no D-pad
    axes[0][0] = 0x1234;
    axes[0][1] = -0x5433;
    axes[1][0] = 0x4567;
    axes[1][1] = -0x7611;
    for (unsigned expected : {0x00c000u, 0x341200u, 0xcdab00u, 0x674500u, 0xef8900u}) {
        retro_run();
        assert(!reported && pixel(0, 0) == expected);
    }
}
} // namespace

int main(int argc, char** argv) {
    assert(argc == 2);
    machineTests(argv[1]);
    retro_set_environment([](unsigned cmd, void* p) {
        if (cmd == 35) {
            auto ports = static_cast<const retro_controller_info*>(p);
            advertised = ports[0].num_types == 1 && ports[0].types[0].id == 5 && !ports[1].types;
            return advertised;
        }
        return cmd == 10 && *static_cast<int*>(p) == 1;
    });
    assert(advertised);
    retro_set_input_poll([] { ++polls; });
    retro_set_input_state([](unsigned port, unsigned dev, unsigned index, unsigned id) {
        if (dev == 5) {
            assert(!port && index < 2 && id < 2);
            return axes[index][id];
        }
        assert(!port && dev == 1 && !index && id < 16);
        return int16_t((buttons >> id) & 1);
    });
    retro_set_video_refresh([](const void* data, unsigned w, unsigned h, size_t pitch) {
        assert(w == width && h == height && pitch == 4*w);
        std::copy_n(static_cast<const uint32_t*>(data), width*height, screen.begin());
        ++frames;
    });
    retro_set_audio_sample_batch([](const int16_t*, size_t n) { assert(n == 800); ++batches; return n; });
    retro_init();
    retro_game_info info{argv[1], nullptr, 0, nullptr};
    assert(!retro_load_game(nullptr));
    assert(retro_load_game(&info));
    retro_run();
    assert(pixel(160, 36) == 0xfff7c9 && pixel(12, 10) == 0x303e5d);
    const auto initial = screen;
    buttons = 1 << 7;
    retro_run();
    assert(pixel(138, 212) != 0x53edce && pixel(183, 212) == 0x53edce);
    buttons = 1 << 6;
    for (int i = 0; i < 90; ++i) retro_run();
    assert(pixel(14, 212) == 0x53edce && pixel(12, 10) == 0x303e5d);
    buttons = 0;
    retro_reset();
    retro_run();
    assert(screen == initial);
    for (int i = 0; i < 90; ++i) retro_run();
    assert(pixel(12, 10) == 0xffea93);
    for (int i = 0; i < 1000; ++i) retro_run();
    assert(!reported && frames == 1183 && polls == frames && batches == frames);
    retro_unload_game();
    retro_run();
    assert(frames == 1183);
    assert(retro_load_game(&info));
    retro_run();
    assert(screen == initial);
    analogTests();
    retro_deinit();
    std::puts("ApexPS2 passed ELF bounds, CPU, memory, DMA, dual analog input, scoring, reset and reload tests");
}
