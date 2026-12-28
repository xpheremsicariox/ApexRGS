// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace apexps2 {

constexpr unsigned width = 320, height = 240;
constexpr unsigned ramSize = 32 * 1024 * 1024;
constexpr unsigned biosSize = 4 * 1024 * 1024;
constexpr unsigned maxFile = 2 * ramSize;

struct PadState {
    uint16_t buttons = 0;
    int16_t leftX = 0, leftY = 0, rightX = 0, rightY = 0;

    uint16_t digital() const;
    uint64_t axes() const;
};

// Everything, including the guest's program counter, belongs to one core instance.
// Guest addresses are offsets only. Nothing in an ELF is executed by the host.
class Machine {
public:
    bool load(const std::vector<uint8_t>& elf);
    bool mapBios(std::vector<uint8_t> image);
    bool hasBios() const { return !bios.empty(); }
    void frame(PadState input);
    const uint32_t* pixels() const { return display.data(); }
    const char* error() const { return fault; }
    uint32_t pc() const { return fault ? currentPc : address; }
    bool fetched() const { return haveInstruction; }
    uint32_t instruction() const { return currentOp; }
    uint32_t v1() const { return uint32_t(gpr[3][0]); }

private:
    using Pair = std::array<uint64_t, 2>;
    std::vector<uint8_t> ram, bios;
    std::array<uint8_t, 16 * 1024> scratch{};
    uint32_t currentPc = 0, currentOp = 0;
    bool haveInstruction = false;
    std::array<Pair, 32> gpr{};
    std::array<uint32_t, width * height> display{};
    uint32_t address = 0, next = 0;
    struct Accumulator {
        uint64_t hi = 0, lo = 0;
        void execute(unsigned fn, uint64_t a, uint64_t b, uint64_t& dst);
    };
    std::array<Accumulator, 2> accumulators{};
    PadState pad;
    const char* fault = nullptr;
    bool vsync = false, yielded = false;
    unsigned budget = 0;
    uint32_t dmaSource = 0, dmaCount = 0;
    unsigned remaining = 0, primitive = 0;
    uint32_t color = 0, offset = 0;
    int firstX = 0, firstY = 0;
    bool first = true;

    void step();
    uint8_t* backing(uint32_t physical, unsigned bytes, bool store);
    bool memory(uint32_t addr, unsigned bytes, Pair& value, bool store);
    void gif(const Pair& data);
    void draw(uint64_t data);
    void stop(const char* reason) { fault = reason; }
};

} // namespace apexps2
