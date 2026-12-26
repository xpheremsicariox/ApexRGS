#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

// Play! exposes 32 MiB of emulated EE system RAM but ignores retro_cheat_set.
// Only named counters for exact releases matched by ApexRGS are accepted.
// No host addresses, downloaded writes, instructions or arbitrary patch parser.
namespace apex {
class PlayAssists {
public:
    static constexpr size_t ramSize = 32u * 1024u * 1024u;
    void clear() { active = 0; }
    bool enabled() const { return active != 0; }

    void enable(const std::string& id) {
        if (id == "SLES-53702_6BA2F6B9/health") active |= Health;
        if (id == "SLES-53702_6BA2F6B9/pesetas") active |= Pesetas;
        if (id == "SLUS-21059_652050D2/p1") active |= P1;
        if (id == "SLUS-21059_652050D2/p2") active |= P2;
        if (id == "SCES-50492_941BB7D9/gil") active |= Gil;
        if (id == "SCUS-97481_2F123FD8/orbs") active |= Orbs;
    }

    void update(void* data, size_t size) const {
        if (!active || !data || size != ramSize || reinterpret_cast<uintptr_t>(data) % 4 != 0) return;
        auto ram = static_cast<uint8_t*>(data);
        if (active & (Health | Pesetas)) {
            const auto maximum = __atomic_load_n(reinterpret_cast<uint16_t*>(ram + 0x42DA78), __ATOMIC_RELAXED);
            if (maximum > 0 && maximum <= 2400) {
                if (active & Health) refill<uint16_t, 0x42DA76>(ram, maximum);
                if (active & Pesetas) refill<uint32_t, 0x42DA6C>(ram, 99999999);
            }
        }
        if (active & P1) refill<uint32_t, 0x3A916C>(ram, 145u << 16);
        if (active & P2) refill<uint32_t, 0x3A9A3C>(ram, 145u << 16);
        if (active & Gil) refill<uint32_t, 0x31A028>(ram, 99999999);
        if (active & Orbs) refill<uint32_t, 0x71C3BC>(ram, 999999);
    }

private:
    enum : unsigned { Health = 1, Pesetas = 2, P1 = 4, P2 = 8, Gil = 16, Orbs = 32 };
    unsigned active = 0;

    // Only replenish a live counter. Skip zero (boot, loading, KO), full or unexpected
    // values. If the VM changed the counter meanwhile, leave it for the next frame.
    template<typename T, size_t offset>
    static void refill(uint8_t* ram, T maximum) {
        static_assert(offset % alignof(T) == 0 && offset + sizeof(T) <= ramSize, "Invalid EE counter");
        auto counter = reinterpret_cast<T*>(ram + offset);
        T value = __atomic_load_n(counter, __ATOMIC_RELAXED);
        if (value && value < maximum)
            __atomic_compare_exchange_n(counter, &value, maximum, false, __ATOMIC_RELAXED, __ATOMIC_RELAXED);
    }
};
}
