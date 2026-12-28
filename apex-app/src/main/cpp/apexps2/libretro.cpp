// SPDX-License-Identifier: GPL-3.0-or-later
// Public libretro ABI v1. The frontend owns the callbacks and their lifetimes.
#include "machine.h"

#include <algorithm>
#include <cstdio>
#include <iterator>
#include <memory>
#include <string>
#include <utility>

using namespace apexps2;
struct retro_system_info {
    const char *name, *version, *extensions;
    bool need_fullpath, block_extract;
};
struct retro_system_av_info {
    struct { unsigned w, h, max_w, max_h; float aspect; } geometry;
    struct { double fps, sample_rate; } timing;
};
struct retro_game_info { const char* path; const void* data; size_t size; const char* meta; };

struct retro_controller_description { const char* desc; unsigned id; };
struct retro_controller_info { const retro_controller_description* types; unsigned num_types; };

namespace {
constexpr unsigned joypadDevice = 1, analogDevice = 5;
constexpr unsigned getSystemDirectory = 9, setControllerInfo = 35;
bool (*environment)(unsigned, void*);
void (*video)(const void*, unsigned, unsigned, size_t);
void (*poll)();
int16_t (*input)(unsigned, unsigned, unsigned, unsigned);
size_t (*audio)(const int16_t*, size_t);
void (*sample)(int16_t, int16_t);
std::unique_ptr<Machine> machine;
std::vector<uint8_t> program;
std::array<uint32_t, width * height> diagnostic;
bool reported = false;

// Display guest failures even on frontends without RETRO_ENVIRONMENT_SET_MESSAGE.
void label(const char* s, int y, uint32_t color) {
    // 3x5 bitmap alphabet, rows packed high to low.
    constexpr uint16_t font[] = {
        0x2bed,0x6bae,0x3923,0x6b6e,0x79a7,0x79a4,0x396b,0x5bed,0x7497,
        0x124e,0x5bad,0x4927,0x5fed,0x5ffd,0x2b6a,0x6ba4,0x2b7b,0x6bad,
        0x388e,0x7492,0x5b6f,0x5b6a,0x5bfd,0x5aad,0x5a92,0x72a7,
        0x7b6f,0x2c97,0x73e7,0x73cf,0x5bc9,0x79cf,0x79ef,0x7252,0x7bef,0x7bcf,
    };
    for (int x = 16; *s && x < int(width) - 8; ++s, x += 8) {
        const int ch = *s | 32;
        const int glyph = ch >= '0' && ch <= '9' ? 26 + ch - '0' : ch - 'a';
        if (glyph < 0 || glyph >= int(std::size(font))) continue;
        for (int i = 0; i < 15; ++i)
            if (font[glyph] & (1 << (14 - i)))
                for (int dy = 0; dy < 2; ++dy)
                    std::fill_n(diagnostic.data() + (y + i / 3 * 2 + dy) * width + x + i % 3 * 2, 2, color);
    }
}

void loadOptionalBios() {
    const char* directory = nullptr;
    if (!environment(getSystemDirectory, &directory) || !directory || !*directory) return;
    const auto path = std::string(directory) + "/apexps2.bin";
    std::unique_ptr<FILE, int (*)(FILE*)> f(std::fopen(path.c_str(), "rb"), std::fclose);
    if (!f || std::fseek(f.get(), 0, SEEK_END) || std::ftell(f.get()) != long(biosSize) ||
        std::fseek(f.get(), 0, SEEK_SET)) return;
    std::vector<uint8_t> bytes(biosSize);
    if (std::fread(bytes.data(), 1, biosSize, f.get()) == biosSize)
        machine->mapBios(std::move(bytes));
}

void showFault() {
    diagnostic.fill(0x101623);
    label("APEXPS2", 38, 0x52ebd2);
    label("Program stopped", 70, 0xffffff);
    label(machine->error(), 90, 0xff9077);
    char detail[40];
    if (machine->fetched() && machine->instruction() == 12) {
        // A kernel syscall usually encodes the service number in v1.
        std::snprintf(detail, sizeof(detail), "PC %08X  OP %08X  V1 %08X",
                      machine->pc(), machine->instruction(), machine->v1());
    } else if (machine->fetched())
        std::snprintf(detail, sizeof(detail), "PC %08X  OP %08X", machine->pc(), machine->instruction());
    else
        std::snprintf(detail, sizeof(detail), "PC %08X  NO FETCH", machine->pc());
    label(detail, 118, 0xffffff);
    label(machine->hasBios() ? "BIOS mapped" : "BIOS absent", 138, 0xd6deef);
    label("Open menu to quit", 184, 0xd6deef);
    std::fprintf(stderr, "ApexPS2: %s  %s\n", machine->error(), detail);
    reported = true;
}
} // namespace

extern "C" {
unsigned retro_api_version() { return 1; }
void retro_set_environment(bool (*fn)(unsigned, void*)) {
    environment = fn;
    static const retro_controller_description controller{"DualShock 2", analogDevice};
    static retro_controller_info ports[] = {{&controller, 1}, {nullptr, 0}};
    if (environment) environment(setControllerInfo, ports);
}
void retro_set_video_refresh(void (*fn)(const void*, unsigned, unsigned, size_t)) { video = fn; }
void retro_set_input_poll(void (*fn)()) { poll = fn; }
void retro_set_input_state(int16_t (*fn)(unsigned, unsigned, unsigned, unsigned)) { input = fn; }
void retro_set_audio_sample_batch(size_t (*fn)(const int16_t*, size_t)) { audio = fn; }
void retro_set_audio_sample(void (*fn)(int16_t, int16_t)) { sample = fn; }
void retro_set_controller_port_device(unsigned, unsigned) {}
void retro_init() {}
void retro_unload_game() {
    machine.reset();
    std::vector<uint8_t>().swap(program);
    reported = false;
}
void retro_deinit() { retro_unload_game(); }
void retro_get_system_info(retro_system_info* out) {
    *out = {"ApexPS2", "0.3", "elf", true, false};
}
void retro_get_system_av_info(retro_system_av_info* out) {
    *out = {{width, height, width, height, 4.0f / 3.0f}, {60.0, 48000.0}};
}

bool retro_load_game(const retro_game_info* info) {
    retro_unload_game();
    int xrgb8888 = 1;
    if (!info || !info->path || !environment || !environment(10, &xrgb8888)) return false;
    std::unique_ptr<FILE, int (*)(FILE*)> f(std::fopen(info->path, "rb"), std::fclose);
    if (!f || std::fseek(f.get(), 0, SEEK_END)) return false;
    const auto size = std::ftell(f.get());
    if (size < 52 || size > long(maxFile) || std::fseek(f.get(), 0, SEEK_SET)) return false;
    try {
        program.resize(size);
        machine = std::make_unique<Machine>();
        if (std::fread(program.data(), 1, size, f.get()) == program.size() && machine->load(program)) {
            loadOptionalBios();
            return true;
        }
    } catch (const std::bad_alloc&) {
        // Treat a low-memory device like a failed game load.
    }
    retro_unload_game();
    return false;
}

void retro_reset() {
    reported = false;
    try {
        if (machine && !machine->load(program)) retro_unload_game();
    } catch (const std::bad_alloc&) { retro_unload_game(); }
}

void retro_run() {
    if (!machine || !video) return;
    if (poll) poll();
    PadState pad;
    if (input) {
        for (unsigned i = 0; i < 16; ++i)
            if (input(0, joypadDevice, 0, i)) pad.buttons |= 1u << i;
        pad.leftX = input(0, analogDevice, 0, 0);
        pad.leftY = input(0, analogDevice, 0, 1);
        pad.rightX = input(0, analogDevice, 1, 0);
        pad.rightY = input(0, analogDevice, 1, 1);
    }
    machine->frame(pad);
    if (machine->error() && !reported) showFault();
    video(reported ? diagnostic.data() : machine->pixels(), width, height, width * sizeof(uint32_t));
    // Pace the frontend without claiming SPU2 support.
    static constexpr int16_t silence[1600] = {};
    if (audio) audio(silence, 800);
    else if (sample) for (int i = 0; i < 800; ++i) sample(0, 0);
}

unsigned retro_get_region() { return 0; }
bool retro_load_game_special(unsigned, const retro_game_info*, size_t) { return false; }
size_t retro_serialize_size() { return 0; }
bool retro_serialize(void*, size_t) { return false; }
bool retro_unserialize(const void*, size_t) { return false; }
void retro_cheat_reset() {}
void retro_cheat_set(unsigned, bool, const char*) {}
void* retro_get_memory_data(unsigned) { return nullptr; }
size_t retro_get_memory_size(unsigned) { return 0; }
} // extern "C"
