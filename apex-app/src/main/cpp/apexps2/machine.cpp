// SPDX-License-Identifier: GPL-3.0-or-later
#include "machine.h"

#include <algorithm>
#include <cstring>
#include <utility>

namespace apexps2 {
namespace {
uint32_t word(const uint8_t* p) {
    return p[0] | (p[1] << 8) | (p[2] << 16) | (uint32_t(p[3]) << 24);
}

uint64_t sx(uint32_t n) { return int32_t(n); }

// Process one 64-bit half of a packed register. Widen each lane before
// clamping so a carry or borrow never spills into the adjacent lane.
uint64_t saturatedUnsigned(uint64_t x, uint64_t y, unsigned bits, bool subtract) {
    const uint64_t mask = (uint64_t{1} << bits) - 1;
    uint64_t result = 0;
    for (unsigned pos = 0; pos < 64; pos += bits) {
        const auto a = (x >> pos) & mask, b = (y >> pos) & mask;
        const auto lane = subtract ? (a < b ? 0 : a - b) : std::min(a + b, mask);
        result |= lane << pos;
    }
    return result;
}

uint32_t physicalAddress(uint32_t addr) {
    if (addr >= 0x80000000 && addr < 0xc0000000) return addr & 0x1fffffff;
    if (addr - 0x20000000u < ramSize || addr - 0x30000000u < ramSize)
        return addr & (ramSize - 1);
    return addr;
}

uint32_t rgb(uint64_t rgba) {
    return ((rgba & 255) << 16) | (rgba & 0xff00) | ((rgba >> 16) & 255);
}
} // namespace

bool Machine::mapBios(std::vector<uint8_t> image) {
    if (image.size() != biosSize) return false;
    bios = std::move(image);
    return true;
}

bool Machine::load(const std::vector<uint8_t>& elf) {
    const auto* p = elf.data();
    if (elf.size() < 52 || elf.size() > maxFile ||
        std::memcmp(p, "\x7f" "ELF\x01\x01\x01", 7) ||
        word(p + 16) != 0x00080002 || word(p + 20) != 1 ||
        (word(p + 36) & 0xff0000) != 0x920000 || word(p + 40) != 0x00200034)
        return false; // ELF32, little-endian MIPS executable, R5900
    const uint32_t entry = word(p + 24), table = word(p + 28);
    const unsigned count = word(p + 44) & 0xffff;
    if (entry % 4 || !count || count > 128 || table < 52 ||
        table > elf.size() || count * 32 > elf.size() - table)
        return false;

    bool executable = false;
    uint32_t total = 0;
    for (unsigned i = 0; i < count; ++i) {
        const auto* segment = p + table + i * 32;
        const auto type = word(segment);
        if (type == 2 || type == 3) return false; // No dynamic linking.
        if (type != 1) continue;
        const auto file = word(segment + 4), start = word(segment + 8);
        const auto size = word(segment + 16), span = word(segment + 20);
        if (file > elf.size() || size > elf.size() - file || size > span ||
            start >= ramSize || span > ramSize - start || span > ramSize - total)
            return false;
        total += span;
        if ((word(segment + 24) & 1) && entry >= start && entry + uint64_t(4) <= start + size)
            executable = true;
    }
    if (!executable) return false;

    // A frontend reset reloads the ELF with the same read-only ROM.
    auto rom = std::move(bios);
    *this = Machine{};
    bios = std::move(rom);
    ram.resize(ramSize);
    for (unsigned i = 0; i < count; ++i) {
        const auto* segment = p + table + i * 32;
        if (word(segment) != 1) continue;
        auto* dest = ram.data() + word(segment + 8);
        std::memset(dest, 0, word(segment + 20));
        std::memcpy(dest, p + word(segment + 4), word(segment + 16));
    }
    address = entry;
    next = entry + 4;
    gpr[29][0] = ramSize - 16;
    return true;
}

uint16_t PadState::digital() const {
    // Older homebrew reads only the button mask. Give a held D-pad priority.
    if (buttons & 0xf0) return buttons;
    constexpr int threshold = 0x3000;
    uint16_t mask = buttons;
    if (leftX <= -threshold) mask |= 1 << 6;
    if (leftX >= threshold) mask |= 1 << 7;
    if (leftY <= -threshold) mask |= 1 << 4;
    if (leftY >= threshold) mask |= 1 << 5;
    return mask;
}

uint64_t PadState::axes() const {
    return uint16_t(leftX) | (uint64_t(uint16_t(leftY)) << 16) |
           (uint64_t(uint16_t(rightX)) << 32) | (uint64_t(uint16_t(rightY)) << 48);
}

// One bounded EE timeslice per frontend frame. Writing 1 to clear CSR.VSINT
// yields until the next vertical blank. Polling loops never block Android.
void Machine::frame(PadState input) {
    if (ram.empty() || fault) return;
    pad = input;
    vsync = true;
    yielded = false;
    budget = 100000;
    while (!yielded && !fault && budget) {
        --budget;
        step();
    }
}

uint8_t* Machine::backing(uint32_t addr, unsigned bytes, bool store) {
    if (addr <= ramSize - bytes) return ram.data() + addr;
    const auto offset = addr - 0x70000000u;
    if (offset <= scratch.size() - bytes) return scratch.data() + offset;
    const auto rom = addr - 0x1fc00000u;
    if (!store && hasBios() && rom <= biosSize - bytes) return bios.data() + rom;
    return nullptr;
}

bool Machine::memory(uint32_t addr, unsigned bytes, Pair& value, bool store) {
    if (addr % bytes) return false;
    addr = physicalAddress(addr);
    if (auto* data = backing(addr, bytes, store)) {
        if (store) std::memcpy(data, value.data(), bytes);
        else std::memcpy(value.data(), data, bytes);
        return true;
    }
    if (addr == 0x12001000) {
        if (!store) value[0] = vsync ? 8 : 0;
        else if (value[0] & 8) {
            vsync = false;
            yielded = true;
        }
        return true;
    }
    if (!store) {
        if (addr == 0x1000a000 || addr == 0x10003020) return true; // DMA idle, FIFO empty
        return false;
    }
    switch (addr) {
    case 0x120000e0: // BGCOLOR
        if (budget < width * height / 16) return false;
        budget -= width * height / 16;
        display.fill(rgb(value[0]));
        break;
    case 0x10006000: // GIF FIFO
        if (bytes != 16) return false;
        gif(value);
        break;
    case 0x1000a010: dmaSource = value[0]; break;
    case 0x1000a020: dmaCount = value[0] & 0xffff; break;
    case 0x1000a000: // GIF normal DMA, no chains
        if (!(value[0] & 0x100)) break;
        if ((value[0] & 0xc) || dmaSource % 16 || dmaSource >= ramSize ||
            dmaCount > (ramSize - dmaSource) / 16 || dmaCount > budget)
            return false;
        budget -= dmaCount;
        while (dmaCount && !fault) {
            Pair packet;
            std::memcpy(packet.data(), ram.data() + dmaSource, 16);
            gif(packet);
            dmaSource += 16;
            --dmaCount;
        }
        break;
    default: return false;
    }
    return true;
}

void Machine::gif(const Pair& data) {
    if (!remaining) {
        // PACKED mode with one A+D register descriptor.
        if ((data[0] >> 58) != 4 || (data[1] & 15) != 14)
            return stop("Unsupported GIF packet");
        remaining = data[0] & 0x7fff;
        if ((data[0] >> 46) & 1) {
            primitive = (data[0] >> 47) & 0x7ff;
            first = true;
        }
        return;
    }
    --remaining;
    switch (data[1] & 255) {
    case 0x00: primitive = data[0] & 0x7ff; first = true; break;
    case 0x01: color = rgb(data[0]); break;
    case 0x05: draw(data[0]); break;
    case 0x18: offset = (data[0] & 0xffff) | ((data[0] >> 16) & 0xffff0000); break;
    case 0x0f: break; // NOP
    default: stop("Unsupported GS register");
    }
}

void Machine::draw(uint64_t data) {
    const int x = (int(data & 65535) - int(offset & 65535)) >> 4;
    const int y = (int((data >> 16) & 65535) - int(offset >> 16)) >> 4;
    if (primitive == 0) {
        if (unsigned(x) < width && unsigned(y) < height) display[y * width + x] = color;
    } else if (primitive == 6) {
        if (first) {
            firstX = x;
            firstY = y;
        } else {
            const int left = std::max(0, std::min(x, firstX));
            const int right = std::min(int(width), std::max(x, firstX));
            const int bottom = std::min(int(height), std::max(y, firstY));
            const int top = std::max(0, std::min(y, firstY));
            if (right > left && bottom > top) {
                const unsigned cost = (right - left) * (bottom - top) / 16 + 1;
                if (cost > budget) return stop("GS drawing budget exceeded");
                budget -= cost;
                for (int row = top; row < bottom; ++row)
                    std::fill_n(display.data() + row * width + left, right - left, color);
            }
        }
        first = !first;
    } else stop("Unsupported GS primitive");
}

// SPECIAL and MMI use the same transfer, multiply and divide functions
// on independent HI/LO banks. Scalar transfers preserve all 64 bits.
void Machine::Accumulator::execute(unsigned fn, uint64_t a, uint64_t b, uint64_t& dst) {
    switch (fn) {
    case 0x10: dst = hi; break;
    case 0x11: hi = a; break;
    case 0x12: dst = lo; break;
    case 0x13: lo = a; break;
    case 0x00: case 0x01: // MADD / MADDU
    case 0x18: case 0x19: { // MULT / MULTU
        uint64_t product = (fn & 1) ? uint64_t(uint32_t(a)) * uint32_t(b)
                                    : uint64_t(int64_t(int32_t(a)) * int32_t(b));
        if (fn < 2) product += (hi << 32) | uint32_t(lo);
        dst = lo = sx(product);
        hi = sx(product >> 32);
        break;
    }
    case 0x1a: { // DIV. Widen first so INT_MIN / -1 is defined.
        const int64_t x = int32_t(a), y = int32_t(b);
        lo = sx(y ? x / y : (x < 0 ? 1 : -1));
        hi = sx(y ? x % y : x);
        break;
    }
    case 0x1b: {
        const uint32_t x = a, y = b;
        lo = sx(y ? x / y : UINT32_MAX);
        hi = sx(y ? x % y : x);
        break;
    }
    }
}

// Scalar subset of the Emotion Engine. The high half of each GPR is
// preserved by scalar operations and transferred by LQ/SQ.
void Machine::step() {
    const uint32_t pc = currentPc = address;
    const auto* source = backing(physicalAddress(pc), 4, false);
    haveInstruction = source && !(pc & 3);
    if (!haveInstruction) return stop("Invalid instruction address");
    const auto op = currentOp = word(source);
    const unsigned rs = (op >> 21) & 31, rt = (op >> 16) & 31, rd = (op >> 11) & 31;
    const unsigned shift = (op >> 6) & 31;
    const auto a = gpr[rs][0], b = gpr[rt][0];
    const int32_t imm = int16_t(op);
    const uint32_t addr = uint32_t(a) + imm;
    auto& dst = gpr[rd][0];
    auto& target = gpr[rt][0];
    // Keep one instruction in the pipeline for branch delay slots.
    address = next;
    next += 4;
    const auto branch = [&](bool take, bool likely = false) {
        if (take) next = pc + 4 + imm * 4;
        else if (likely) {
            address = next; // Annul the delay slot on a failed likely branch.
            next += 4;
        }
    };
    const auto checked = [&](uint64_t& out, auto left, auto right, bool subtract = false) {
        decltype(left) result;
        const bool overflow = subtract ? __builtin_sub_overflow(left, right, &result)
                                       : __builtin_add_overflow(left, right, &result);
        if (overflow) stop("EE integer overflow");
        else out = result;
    };
    switch (op >> 26) {
    case 0:
        switch (op & 63) {
        case 0x00: dst = sx(b << shift); break;
        case 0x02: dst = sx(uint32_t(b) >> shift); break;
        case 0x03: dst = sx(int32_t(b) >> shift); break;
        case 0x04: dst = sx(b << (a & 31)); break;
        case 0x06: dst = sx(uint32_t(b) >> (a & 31)); break;
        case 0x07: dst = sx(int32_t(b) >> (a & 31)); break;
        case 0x08: next = a; break;
        case 0x09: next = a; dst = sx(pc + 8); break;
        case 0x0a: if (!b) dst = a; break;
        case 0x0b: if (b) dst = a; break;
        case 0x0c:
            // Explicit homebrew extension, separate from PS2 kernel calls.
            if ((op >> 6) == 0x4150) {
                gpr[2][0] = pad.digital();
            } else if ((op >> 6) == 0x4151) {
                // Read raw buttons and four signed axes from the same frame.
                gpr[2][0] = pad.buttons;
                gpr[3][0] = pad.axes();
            } else return stop("Unsupported kernel call");
            break;
        case 0x0f: break; // SYNC, single threaded
        case 0x14: dst = b << (a & 63); break;
        case 0x16: dst = b >> (a & 63); break;
        case 0x17: dst = int64_t(b) >> (a & 63); break;
        case 0x10: case 0x11: case 0x12: case 0x13:
        case 0x18: case 0x19: case 0x1a: case 0x1b:
            accumulators[0].execute(op & 63, a, b, dst);
            break;
        case 0x20: checked(dst, int32_t(a), int32_t(b)); break;
        case 0x21: dst = sx(a + b); break;
        case 0x22: checked(dst, int32_t(a), int32_t(b), true); break;
        case 0x23: dst = sx(a - b); break;
        case 0x24: dst = a & b; break;
        case 0x25: dst = a | b; break;
        case 0x26: dst = a ^ b; break;
        case 0x27: dst = ~(a | b); break;
        case 0x2a: dst = int64_t(a) < int64_t(b); break;
        case 0x2b: dst = a < b; break;
        case 0x2c: checked(dst, int64_t(a), int64_t(b)); break;
        case 0x2d: dst = a + b; break;
        case 0x2e: checked(dst, int64_t(a), int64_t(b), true); break;
        case 0x2f: dst = a - b; break;
        case 0x38: dst = b << shift; break;
        case 0x3a: dst = b >> shift; break;
        case 0x3b: dst = int64_t(b) >> shift; break;
        case 0x3c: dst = b << (shift + 32); break;
        case 0x3e: dst = b >> (shift + 32); break;
        case 0x3f: dst = int64_t(b) >> (shift + 32); break;
        default: stop("Unsupported EE special instruction");
        }
        break;
    case 0x01:
        if (rt & 0x0c) return stop("Unsupported REGIMM instruction");
        if (rt & 16) gpr[31][0] = sx(pc + 8);
        branch((int64_t(a) < 0) == !(rt & 1), rt & 2);
        break;
    case 0x03: gpr[31][0] = sx(pc + 8); [[fallthrough]];
    case 0x02: next = ((pc + 4) & 0xf0000000) | ((op & 0x3ffffff) << 2); break;
    case 0x04: branch(a == b); break;
    case 0x05: branch(a != b); break;
    case 0x06: branch(int64_t(a) <= 0); break;
    case 0x07: branch(int64_t(a) > 0); break;
    case 0x08: checked(target, int32_t(a), imm); break;
    case 0x09: target = sx(a + imm); break;
    case 0x0a: target = int64_t(a) < imm; break;
    case 0x0b: target = a < uint64_t(imm); break;
    case 0x0c: target = a & uint16_t(op); break;
    case 0x0d: target = a | uint16_t(op); break;
    case 0x0e: target = a ^ uint16_t(op); break;
    case 0x0f: target = sx(op << 16); break;
    case 0x14: branch(a == b, true); break;
    case 0x15: branch(a != b, true); break;
    case 0x16: branch(int64_t(a) <= 0, true); break;
    case 0x17: branch(int64_t(a) > 0, true); break;
    case 0x18: checked(target, int64_t(a), int64_t(imm)); break;
    case 0x19: target = a + imm; break;
    case 0x1c: {
        const auto fn = op & 63;
        if ((fn >= 0x10 && fn <= 0x13) || (fn >= 0x18 && fn <= 0x1b)) {
            accumulators[1].execute(fn, a, b, dst);
            break;
        }
        if (fn == 0x00 || fn == 0x01 || fn == 0x20 || fn == 0x21) {
            // MADD(U)1 selects the second accumulator with function bit 5.
            accumulators[fn >> 5].execute(fn & 1, a, b, dst);
            break;
        }
        if (fn == 0x28) { // MMI1. Bit 0 selects subtraction.
            unsigned bits;
            switch (shift) {
            case 0x10: case 0x11: bits = 32; break; // PADDUW / PSUBUW
            case 0x14: case 0x15: bits = 16; break; // PADDUH / PSUBUH
            case 0x18: case 0x19: bits = 8; break;  // PADDUB / PSUBUB
            default: return stop("Unsupported EE MMI instruction");
            }
            for (unsigned i = 0; i < 2; ++i)
                gpr[rd][i] = saturatedUnsigned(gpr[rs][i], gpr[rt][i], bits, shift & 1);
            break;
        }
        // MMI2/MMI3 logical operations span both halves of a GPR.
        if ((fn != 0x09 && fn != 0x29) || (shift != 0x12 && shift != 0x13))
            return stop("Unsupported EE MMI instruction");
        for (unsigned i = 0; i < 2; ++i) {
            const auto x = gpr[rs][i], y = gpr[rt][i];
            if (fn == 0x09) gpr[rd][i] = shift == 0x12 ? (x & y) : (x ^ y);
            else gpr[rd][i] = shift == 0x12 ? (x | y) : ~(x | y);
        }
        break;
    }
    case 0x1a: case 0x1b: case 0x22: case 0x26: // LDL/LDR, LWL/LWR
    case 0x2a: case 0x2e: case 0x2c: case 0x2d: { // SWL/SWR, SDL/SDR
        const unsigned code = op >> 26;
        const bool store = code >= 0x2a;
        const bool wide = code <= 0x1b || code == 0x2c || code == 0x2d;
        const bool left = !(code & (wide ? 1 : 4));
        const unsigned bytes = wide ? 8 : 4;
        const unsigned index = addr % bytes;
        auto* data = backing(physicalAddress(addr - index), bytes, store);
        if (!data) return stop(store ? "Invalid EE store" : "Invalid EE load");
        // Little-endian left merges end at addr, right merges start there.
        const unsigned count = left ? index + 1 : bytes - index;
        auto* reg = reinterpret_cast<uint8_t*>(&target) + (left ? bytes - count : 0);
        data += left ? 0 : index;
        if (store) std::memcpy(data, reg, count);
        else {
            std::memcpy(reg, data, count);
            if (!wide) target = sx(target);
        }
        break;
    }
    case 0x33: break; // PREF is a non-faulting cache hint.
    case 0x1e: case 0x20: case 0x21: case 0x23: case 0x24:
    case 0x25: case 0x27: case 0x37: {
        Pair value{};
        const unsigned code = op >> 26;
        const unsigned bytes = code == 0x1e ? 16 : code == 0x37 ? 8 : (code & 3) + 1;
        if (!memory(addr, bytes, value, false)) return stop("Invalid EE load");
        if (code == 0x1e) gpr[rt] = value;
        else if (code == 0x20) target = int8_t(value[0]);
        else if (code == 0x21) target = int16_t(value[0]);
        else if (code == 0x23) target = sx(value[0]);
        else target = value[0];
        break;
    }
    case 0x1f: case 0x28: case 0x29: case 0x2b: case 0x3f: {
        const unsigned code = op >> 26;
        const unsigned bytes = code == 0x1f ? 16 : code == 0x3f ? 8 : (code & 3) + 1;
        if (!memory(addr, bytes, gpr[rt], true)) return stop("Invalid EE store");
        break;
    }
    default: stop("Unsupported EE instruction");
    }
    gpr[0] = {};
}

} // namespace apexps2
