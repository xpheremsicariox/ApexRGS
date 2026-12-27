#pragma once

#include <array>
#include <cstdint>
#include <string>

// Flycast exposes the Dreamcast's little-endian main RAM through libretro.
// Only constant, aligned writes to that exact buffer are supported.
namespace apex {
class FlycastCheats {
    struct Entry { uint32_t offset, width, value; };
    static constexpr uint32_t ramSize = 16u * 1024u * 1024u;
    std::array<Entry, 1536> entries{};
    size_t count = 0;

    static bool hex(const std::string& s, size_t& pos, unsigned digits, uint32_t& value) {
        value = 0;
        for (unsigned i = 0; i < digits; i++) {
            if (pos >= s.size()) return false;
            char c = s[pos++];
            value <<= 4;
            if (c >= '0' && c <= '9') value |= c - '0';
            else if (c >= 'A' && c <= 'F') value |= c - 'A' + 10;
            else return false;
        }
        return true;
    }

public:
    void clear() { count = 0; }
    bool enabled() const { return count != 0; }

    // One switch can contain several linked fields. Reject the entire group on error.
    bool enable(const std::string& code) {
        size_t next = count;
        size_t pos = 0;
        while (true) {
            if (next >= entries.size() || pos + 10 > code.size()) return false;
            Entry e{};
            e.width = code[pos++] - '0';
            if (e.width != 1 && e.width != 2 && e.width != 4) return false;
            if (code[pos++] != ':' || !hex(code, pos, 6, e.offset) || code[pos++] != ':' ||
                !hex(code, pos, e.width * 2, e.value)) return false;
            if (e.offset > ramSize - e.width || e.offset % e.width != 0) return false;
            entries[next++] = e;
            if (pos == code.size()) break;
            if (code[pos++] != '+') return false;
        }
        count = next;
        return true;
    }

    void update(void* data, size_t size) const {
        if (!data || size != ramSize || reinterpret_cast<uintptr_t>(data) % 4 != 0) return;
        auto ram = static_cast<uint8_t*>(data);
        for (size_t i = 0; i < count; i++) {
            const auto& e = entries[i];
            auto ptr = ram + e.offset;
            switch (e.width) {
                case 1: __atomic_store_n(ptr, uint8_t(e.value), __ATOMIC_RELAXED); break;
                case 2: __atomic_store_n(reinterpret_cast<uint16_t*>(ptr), uint16_t(e.value), __ATOMIC_RELAXED); break;
                case 4: __atomic_store_n(reinterpret_cast<uint32_t*>(ptr), e.value, __ATOMIC_RELAXED); break;
            }
        }
    }
};
}
