// SPDX-License-Identifier: GPL-3.0-or-later
// Build against the same frontend boundary used by the Android library.
#include "libretro.cpp"

#include <cassert>
#include <cstdlib>
#include <fstream>

namespace {
unsigned frames, polls, batches;
uint16_t buttons;
int16_t axes[2][2];
bool advertised;
const char* systemDirectory = nullptr;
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

// Run short guest programs through the real interpreter. The low three bytes
// of t1 are visible on the first pixel after the guest yields at VBlank.
void probe(std::initializer_list<uint32_t> ops, uint32_t expected, size_t leadingNops = 0) {
    auto elf = program;
    size_t cursor = 128;
    while (leadingNops > 0) {
        put(elf, cursor, 0);
        cursor += 4;
        --leadingNops;
    }
    for (auto op : ops) {
        put(elf, cursor, op);
        cursor += 4;
    }
    put(elf, cursor, 0x3c081200);      // lui t0,0x1200
    put(elf, cursor+4, 0xfd0900e0);    // sd t1,BGCOLOR(t0)
    put(elf, cursor+8, 0x24090008);
    put(elf, cursor+12, 0xfd091000);   // sd t1,CSR(t0)
    assert(machine->load(elf));
    machine->frame({});
    assert(!machine->error() && machine->pixels()[0] == expected);
}

void packedArithmeticTests() {
    // Reproduce the reported stop at 00100008. Seed both halves of at with
    // ones so treating PADDUW at,zero,zero as a no-op would fail.
    assert(!machine->hasBios());
    probe({0x70000ce9, 0, 0x70000c28, 0x7c010000, 0x8c09000c, 0x01214825}, 0);
    // Use t1 as both source and destination. Check saturation at each width,
    // independent adjacent lanes and the high word via SQ followed by LW.
    probe({0x70004ce9, 0x71294c28, 0x7c090000, 0x8c09000c}, 0xffffff);
    probe({0x24090001, 0x240a0002, 0x712a4c68}, 0);
    probe({0x3c090003, 0x3529ffff, 0x240a0002, 0x712a4d28}, 0xffff03);
    probe({0x3c090003, 0x240a0002, 0x712a4d68}, 0x000003);
    probe({0x340901fe, 0x340a0205, 0x712a4e28}, 0xff0300);
    probe({0x34090501, 0x340a0203, 0x712a4e68}, 0x000300);
}

void accumulatorTests() {
    // Separate primary and secondary banks. Preserve 64-bit transfers and
    // read the two halves after overwriting the other bank.
    probe({0x24090023, 0x01200011, 0x24090042, 0x71200011, 0x00004810}, 0x230000);
    probe({0x24090023, 0x71200013, 0x24090042, 0x01200013, 0x70004812}, 0x230000);
    probe({0x24090035, 0x0009483c, 0x71200011, 0x70004810, 0x0009483e}, 0x350000);
    // MULT1/MULTU1 and DIV1/DIVU1, including signed division by zero.
    probe({0x2409fffe, 0x240a0003, 0x712a4818}, 0xfaffff);
    probe({0x2409fffe, 0x240a0003, 0x712a0019, 0x70004810}, 0x020000);
    probe({0x2409fff9, 0x240a0002, 0x712a001a, 0x70004812}, 0xfdffff);
    probe({0x2409fff9, 0x7120001a, 0x70004812}, 0x010000);
    probe({0x2409ffff, 0x240a0007, 0x712a001b, 0x70004810}, 0x030000);
    // MADD1 carries out of LO1 into HI1. MADDU uses the primary bank.
    probe({0x2409ffff, 0x71200013, 0x24090001, 0x71290020, 0x70004810}, 0x010000);
    probe({0x2409ffff, 0x240a0002, 0x712a0001, 0x00004810}, 0x010000);
}

void cpuTests() {
    probe({0x24090002, 0x51200002, 0x44000000, 0x21290003}, 0x050000); // BEQL annul
    probe({0x2409ffff, 0x05300002, 0x21290003, 0x44000000, 0x33e900ff}, 0x0c0000); // BLTZAL
    probe({0x2409fff9, 0x240a0002, 0x012a001a, 0x00004812}, 0xfdffff); // -7 / 2
    probe({0x2409fff9, 0x0120001a, 0x00004812}, 0x010000); // DIV by zero
    probe({0x3c098000, 0x240affff, 0x012a001a, 0x00004812, 0x00094fc2}, 0x010000);
    probe({0x2409ffff, 0x240a0007, 0x012a001b, 0x00004810}, 0x030000); // DIVU remainder
    probe({0x24090004, 0x240a0028, 0x01494814, 0x01494816}, 0x040000); // DSLLV/DSRLV
    probe({0x24090005, 0x240a0003, 0x712a4cc9}, 0x060000); // PXOR
    probe({0x3c0a7000, 0x2409005a, 0xad493ffc, 0x8d493ffc}, 0x5a0000); // last scratch word
    probe({0x3c0a2000, 0x2409006b, 0xad490004, 0x3c0a3000, 0x8d490004}, 0x6b0000);
    // Unaligned stores and loads spanning consecutive aligned words.
    probe({0x3c091234, 0x35295678, 0xa8090004, 0xb8090001, 0x24090000,
           0x88090004, 0x98090001}, 0x785634);
    probe({0x3c091234, 0x35295678, 0x0009483c, 0xb009000a, 0xb4090003,
           0x24090000, 0x6809000a, 0x6c090003, 0x0009483e}, 0x785634);
    auto elf = program;
    put(elf, 128, 0x10000002);
    put(elf, 132, 0x44000000); // COP1 in a taken branch's delay slot
    assert(machine->load(elf));
    machine->frame({});
    assert(machine->error() && machine->pc() == 0x100004 && machine->fetched());
    assert(machine->instruction() == 0x44000000);
    showFault();
    assert(reported && diagnostic[118 * width + 16 + 3 * 8] == 0xffffff); // first PC digit
    reported = false;
    put(elf, 128, 0x24030042); // addiu v1,zero,0x42
    put(elf, 132, 12); // syscall
    assert(machine->load(elf));
    machine->frame({});
    assert(machine->error() && machine->instruction() == 12 && machine->v1() == 0x42);
    put(elf, 128, 0x3c098000);
    put(elf, 132, 0x2129ffff); // ADDI INT_MIN,-1
    assert(machine->load(elf));
    machine->frame({});
    assert(machine->error() && machine->pc() == 0x100004 && machine->instruction() == 0x2129ffff);
    put(elf, 128, 0x3c09bfc0);
    put(elf, 132, 0x01200008); // JR to absent BIOS
    put(elf, 136, 0);
    assert(machine->load(elf));
    machine->frame({});
    assert(machine->error() && !machine->fetched() && machine->pc() == 0xbfc00000);
}

void biosTests(const retro_game_info& info, const char* directory) {
    systemDirectory = directory;
    const auto path = std::string(directory) + "/apexps2.bin";
    // Never overwrite an existing file if the host test is invoked directly.
    auto* file = std::fopen(path.c_str(), "wbx");
    if (!file) std::abort();
    std::fputc('x', file);
    std::fclose(file);
    assert(retro_load_game(&info) && !machine->hasBios());
    std::vector<uint8_t> data(biosSize);
    put(data, 0, 0x2409007a); // addiu t1,zero,0x7a
    put(data, 4, 0x03e00008); // jr ra
    data.back() = 0x4b;
    std::ofstream(path, std::ios::binary).write(reinterpret_cast<const char*>(data.data()), data.size());
    assert(retro_load_game(&info) && machine->hasBios());
    retro_reset();
    assert(machine->hasBios());
    // Seed HI1 and LO1, then execute the reported MTHI1 zero at PC
    // 00100080 with a mapped ROM and check both startup clears.
    probe({0x24090007, 0x71200011, 0x71200013, 0x70000011, 0x70000013,
           0x70004810, 0x70005012, 0x012a4825}, 0, 29);
    probe({0x3c0a1fc0, 0x91490000}, 0x7a0000);
    probe({0x3c0aa000, 0x9149ffff}, 0x4b0000); // 0x9fffffff
    probe({0x3c0abfc0, 0x0140f809, 0}, 0x7a0000); // JALR into ROM and return
    auto elf = program;
    put(elf, 128, 0x3c0abfc0);
    put(elf, 132, 0xad400000); // ROM write
    assert(machine->load(elf));
    machine->frame({});
    assert(machine->error() && machine->pc() == 0x100004);
    probe({0x3c0abfc0, 0x91490000}, 0x7a0000);
    assert(std::remove(path.c_str()) == 0);
    assert(retro_load_game(&info) && !machine->hasBios());
    systemDirectory = nullptr;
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
    assert(argc == 2 || argc == 3);
    machineTests(argv[1]);
    retro_set_environment([](unsigned cmd, void* p) {
        if (cmd == 9 && systemDirectory) {
            *static_cast<const char**>(p) = systemDirectory;
            return true;
        }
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
    packedArithmeticTests();
    accumulatorTests();
    cpuTests();
    if (argc == 3) biosTests(info, argv[2]);
    retro_deinit();
    std::puts("ApexPS2 passed ELF bounds, CPU, fault diagnostics, memory, DMA, dual analog input, scoring, reset and reload tests");
}
