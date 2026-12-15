#!/usr/bin/env python3
"""Fail the release if the native solver is absent or cannot load on 16 KB pages."""
import pathlib
import struct
import sys
import zipfile

apk = pathlib.Path(sys.argv[1])
assert apk.is_file(), apk
with zipfile.ZipFile(apk) as z:
    for abi, machine in (("arm64-v8a", 183), ("x86_64", 62)):
        name = f"lib/{abi}/libterraroll.so"
        data = z.read(name)
        assert data[:6] == b"\x7fELF\x02\x01", f"Not a 64-bit little-endian ELF: {name}"
        assert struct.unpack_from("<H", data, 18)[0] == machine, name
        phoff = struct.unpack_from("<Q", data, 32)[0]
        entsize, n = struct.unpack_from("<HH", data, 54)
        assert entsize >= 56 and phoff + n * entsize <= len(data), name
        loads = []
        for i in range(n):
            off = phoff + i * entsize
            typ, flags, p_offset, vaddr, paddr, filesz, memsz, align = struct.unpack_from("<IIQQQQQQ", data, off)
            if typ == 1:
                assert align >= 16384 and (p_offset-vaddr)%16384 == 0, (name, align, p_offset, vaddr)
                loads.append(align)
        assert loads, name
        for symbol in (b"Java_com_techwadh_engine_TerraNative_create", b"Java_com_techwadh_engine_TerraNative_step", b"Java_com_techwadh_engine_TerraNative_jump", b"Java_com_techwadh_engine_TerraNative_rebase", b"Java_com_techwadh_engine_TerraNative_createAdvanced", b"Java_com_techwadh_engine_TerraNative_rebaseAdvanced", b"Java_com_techwadh_engine_TerraNative_guidedStep", b"Java_com_techwadh_engine_TerraNative_bridgePoses", b"Java_com_techwadh_engine_TerraNative_probe"):
            assert symbol in data, (name, symbol)
        print("PASS native solver ABI, JNI exports and ELF load alignment:", name, len(data), loads)
    assert "assets/licenses/JoltPhysics.txt" in z.namelist()
