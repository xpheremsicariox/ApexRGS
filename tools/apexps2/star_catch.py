#!/usr/bin/env python3
"""Build Star Catch, an original ApexPS2 homebrew ELF, using only Python 3.

All play logic runs as guest R5900 code. Input uses the experimental ApexPS2
pad syscall. Rendering uses a PACKED A+D buffer in EE RAM and GIF normal DMA.
"""
import struct
import sys
from pathlib import Path

ENTRY = 0x100000
PACKETS = ENTRY + 0x4000
code, labels, fixups = [], {}, []
packets = bytearray(16)


def emit(instruction):
    code.append(instruction)


def imm(op, dst, src, value):
    emit(op << 26 | src << 21 | dst << 16 | (value & 65535))


def reg(fn, dst, a, b, shift=0):
    emit(a << 21 | b << 16 | dst << 11 | shift << 6 | fn)


def load(dst, value):
    imm(15, dst, 0, value >> 16)
    imm(13, dst, dst, value)


def add(dst, src, n):
    imm(9, dst, src, n)


def mark(label):
    labels[label] = len(code)


def branch(op, a, b, label):
    fixups.append((len(code), label))
    imm(op, b, a, 0)
    emit(0)  # branch delay slot


def ad(value, address):
    start = len(packets)
    packets.extend(struct.pack("<QQ", value, address))
    return start


def rect(x, y, w, h, rgb, move_x=0, move_y=0):
    ad(int.from_bytes(bytes.fromhex(rgb), "little") | 0x80000000, 1)
    for px, py in ((x, y), (x+w, y+h)):
        pos = ad(((0 if move_y else py) << 20) | ((0 if move_x else px) << 4), 5)
        for axis, amount, offset in ((move_x, px, pos), (move_y, py, pos+2)):
            if axis:
                add(8, axis, amount)
                reg(0, 8, 0, 8, 4)  # SLL, convert to 12.4 GS coordinates
                imm(0x29, 8, 16, offset)  # SH


# s0 packet pointer, s1 paddle, s2/s3 star, s4 streak, s5 seed.
load(16, PACKETS)
add(17, 0, 138)
add(18, 0, 160)
add(19, 0, 34)
add(20, 0, 0)
add(21, 0, 81)
load(22, 0x1000a000)
load(23, 0x12001000)

mark("frame")
emit((0x4150 << 6) | 12)  # read RetroPad mask into v0
imm(12, 8, 2, 1 << 6)
branch(4, 8, 0, "right")
imm(11, 9, 17, 13)
branch(5, 9, 0, "right")
add(17, 17, -3)
mark("right")
imm(12, 8, 2, 1 << 7)
branch(4, 8, 0, "fall")
imm(11, 9, 17, 266)
branch(4, 9, 0, "fall")
add(17, 17, 3)
mark("fall")
add(19, 19, 2)
imm(11, 8, 19, 203)
branch(5, 8, 0, "paint")
reg(0x23, 8, 18, 17)  # SUBU star.x - paddle.x
imm(11, 8, 8, 45)
branch(4, 8, 0, "miss")
add(20, 20, 1)
imm(11, 8, 20, 11)
branch(5, 8, 0, "respawn")
mark("miss")
add(20, 0, 0)
mark("respawn")
add(19, 0, 34)
add(21, 21, 107)
imm(12, 21, 21, 255)
add(18, 21, 32)

mark("paint")
ad(6, 0)  # GS PRIM = untextured sprite
rect(0, 0, 320, 240, "0a1022")
rect(7, 28, 306, 195, "142041")
for i in range(12):
    rect(8, 31+i*16, 304, 1, "1a294d")
for i in range(23):
    rect(16+(i*67)%282, 38+(i*47)%153, 2, 2, "446197" if i%3 else "7aa4d8")
for i in range(10):
    rect(11+30*i, 10, 26, 8, "303e5d")
    imm(11, 8, 20, i+1)
    branch(5, 8, 0, f"empty{i}")
    # Recolor the last sprite's RGBAQ packet while this segment is lit.
    load(9, 0x0093eaff)
    branch(4, 0, 0, f"write{i}")
    mark(f"empty{i}")
    load(9, 0x005d3e30)
    mark(f"write{i}")
    imm(0x2b, 9, 16, len(packets)-48)

# Hinged paddle, bright falling star and its trail.
rect(0, 213, 44, 7, "267d99", 17)
rect(0, 210, 44, 6, "53edce", 17)
rect(5, 210, 34, 2, "dcfff6", 17)
rect(0, 207, 4, 6, "53edce", 17)
rect(40, 207, 4, 6, "53edce", 17)
rect(-1, -19, 2, 12, "835c56", 18, 19)
rect(-3, -5, 6, 10, "ff9f55", 18, 19)
rect(-7, -1, 14, 2, "ffea93", 18, 19)
rect(-1, -7, 2, 14, "ffea93", 18, 19)
rect(-3, -3, 6, 6, "fff7c9", 18, 19)
rect(7, 226, 306, 2, "3a5480")

qwc = len(packets) // 16
struct.pack_into("<QQ", packets, 0, (1 << 60) | 0x8000 | (qwc-1), 14)
imm(0x2b, 16, 22, 0x10)  # GIF_MADR
add(8, 0, qwc)
imm(0x2b, 8, 22, 0x20)   # GIF_QWC
add(8, 0, 0x101)
imm(0x2b, 8, 22, 0)      # GIF_CHCR
add(8, 0, 8)
imm(0x3f, 8, 23, 0)      # GS CSR VSINT acknowledge
branch(4, 0, 0, "frame")

for index, name in fixups:
    code[index] |= (labels[name] - index - 1) & 65535
body = struct.pack(f"<{len(code)}I", *code)
assert len(body) <= PACKETS - ENTRY
body = body.ljust(PACKETS - ENTRY, b"\0") + packets
header = struct.pack("<16sHHIIIIIHHHHHH", b"\x7fELF\x01\x01\x01", 2, 8, 1, ENTRY,
                     52, 0, 0x20920001, 52, 32, 1, 0, 0, 0)
segment = struct.pack("<8I", 1, 128, ENTRY, ENTRY, len(body), len(body), 7, 128)
Path(sys.argv[1]).write_bytes((header+segment).ljust(128, b"\0") + body)
