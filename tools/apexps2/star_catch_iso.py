#!/usr/bin/env python3
"""Build a reproducible ISO 9660 test disc containing the original Star Catch ELF."""
from pathlib import Path
from struct import pack
import sys

BLOCK = 2048
elf = Path(sys.argv[1]).read_bytes()
cnf = b"BOOT2 = cdrom0:\\GAME\\STAR.ELF;1\r\nVER = 1.00\r\nVMODE = NTSC\r\n"
blocks = 23 + (len(elf) + BLOCK - 1) // BLOCK
image = bytearray(blocks * BLOCK)


def put(block, offset, data):
    start = block * BLOCK + offset
    image[start:start + len(data)] = data


def both(fmt, value):
    return pack('<' + fmt, value) + pack('>' + fmt, value)


def record(extent, name, size=None):
    length = 33 + len(name) + (len(name) % 2 == 0)
    data = (bytes([length, 0]) + both('I', extent) + both('I', BLOCK if size is None else size)
            + bytes([126, 1, 1, 0, 0, 0, 0, 2 if size is None else 0, 0, 0])
            + both('H', 1) + bytes([len(name)]) + name)
    return data.ljust(length, b'\0')


for order, block in [('<', 18), ('>', 19)]:
    table = (pack(order + 'BBIH', 1, 0, 20, 1) + b'\0\0'
             + pack(order + 'BBIH', 4, 0, 21, 1) + b'GAME')
    put(block, 0, table)

put(16, 0, b'\x01CD001\x01\0')
put(16, 8, b'PLAYSTATION'.ljust(32) + b'STAR_CATCH_ISO'.ljust(32))
put(16, 80, both('I', blocks))
put(16, 120, both('H', 1) + both('H', 1) + both('H', BLOCK) + both('I', len(table)))
put(16, 140, pack('<II', 18, 0) + pack('>II', 19, 0))
put(16, 156, record(20, b'\0'))
put(16, 190, b' ' * 623)
put(16, 813, (b'2026010100000000\0' * 2) + (b'0000000000000000\0' * 2) + b'\x01')
put(17, 0, b'\xffCD001\x01')
put(20, 0, record(20, b'\0') + record(20, b'\1') + record(21, b'GAME')
    + record(22, b'SYSTEM.CNF;1', len(cnf)))
put(21, 0, record(21, b'\0') + record(20, b'\1') + record(23, b'STAR.ELF;1', len(elf)))
put(22, 0, cnf)
put(23, 0, elf)
Path(sys.argv[2]).write_bytes(image)
