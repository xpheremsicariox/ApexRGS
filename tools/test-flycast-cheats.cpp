#include "flycast-cheats.h"
#include <cassert>
#include <vector>

int main() {
    apex::FlycastCheats codes;
    std::vector<uint32_t> ram(4 * 1024 * 1024);
    const size_t size = ram.size() * 4;
    for (auto bad : {"", "1:000001:01+4:FFFFFE:12345678", "2:000001:1234", "8:000000:00",
                     "1:000001:1G", "1:000001:010", "1:000001:01+", "4:000000:AA"}) {
        assert(!codes.enable(bad));
        assert(!codes.enabled());
    }
    assert(codes.enable("1:000001:FF+2:000002:1234+4:FFFFFC:DEADBEEF"));
    codes.update(ram.data(), size - 1);
    codes.update(nullptr, size);
    assert(ram[0] == 0 && ram.back() == 0);
    codes.update(ram.data(), size);
    assert(ram[0] == 0x1234FF00 && ram.back() == 0xDEADBEEF);
    codes.clear();
    ram[0] = 0;
    codes.update(ram.data(), size);
    assert(ram[0] == 0);
}
