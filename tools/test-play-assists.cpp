#include "play-assists.h"
#include <cassert>
#include <vector>

int main() {
    apex::PlayAssists assists;
    std::vector<uint32_t> memory(assists.ramSize / 4);
    auto tick = [&] { assists.update(memory.data(), assists.ramSize); };
    assists.enable("SLES-53702_00000000/health");
    assert(!assists.enabled());
    assists.enable("SLES-53702_6BA2F6B9/health");
    assists.enable("SLES-53702_6BA2F6B9/pesetas");
    auto& money = memory[0x42DA6C / 4];
    auto& health = memory[0x42DA74 / 4];
    money = 500;
    health = (20u << 16) | 42;
    tick();
    assert(money == 500);
    memory[0x42DA78 / 4] = 600;
    assists.update(memory.data(), assists.ramSize - 1);
    assists.update(nullptr, assists.ramSize);
    assert(money == 500);
    tick();
    assert(money == 99999999 && health == ((600u << 16) | 42));
    assists.clear();
    money = 50;
    tick();
    assert(money == 50);
    auto check = [&](const char* token, size_t offset, uint32_t cap) {
        assists.enable(token);
        auto& value = memory[offset / 4];
        tick();
        assert(value == 0);
        value = 1;
        tick();
        assert(value == cap);
        value = cap + 1;
        tick();
        assert(value == cap + 1);
        assists.clear();
    };
    check("SLUS-21059_652050D2/p1", 0x3A916C, 145u << 16);
    check("SLUS-21059_652050D2/p2", 0x3A9A3C, 145u << 16);
    check("SCES-50492_941BB7D9/gil", 0x31A028, 99999999);
    check("SCUS-97481_2F123FD8/orbs", 0x71C3BC, 999999);
}
