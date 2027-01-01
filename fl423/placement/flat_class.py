"""Rewrite internal names/descriptors in copied MITE 196 classes to flat net.minecraft.* package.

Used only as a compile-time shim for FL4.2.3 test jar building classes, which still
reference flat net.minecraft.Block / net.minecraft.World (handled at runtime by
FishLoader 4.2.3 FMLClassTransformer + LegacyMappings).
"""
import struct
import sys

PKGS = {
    "block", "world", "entity", "entity/player", "item", "inventory",
    "tileentity", "nbt", "util", "material", "world/biome", "block/material",
}


def rewrite_utf8(s):
    for p in sorted(PKGS, key=len, reverse=True):
        s = s.replace("net/minecraft/" + p + "/", "net/minecraft/")
    return s


def rewrite_class(data):
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    cp_count = struct.unpack_from(">H", data, 8)[0]
    pos = 10
    out = bytearray(data[:10])
    i = 1
    while i < cp_count:
        tag = data[pos]
        out.append(tag)
        pos += 1
        if tag == 1:  # Utf8
            length = struct.unpack_from(">H", data, pos)[0]
            pos += 2
            raw = data[pos:pos + length]
            pos += length
            val = raw.decode("utf-8", "replace")
            new = rewrite_utf8(val)
            nb = new.encode("utf-8")
            out += struct.pack(">H", len(nb)) + nb
        elif tag in (7, 8, 16, 19, 20):  # 2-byte operand
            out += data[pos:pos + 2]; pos += 2
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):  # 4-byte
            out += data[pos:pos + 4]; pos += 4
        elif tag in (5, 6):  # 8-byte, takes 2 slots
            out += data[pos:pos + 8]; pos += 8
            i += 2
            continue
        elif tag == 15:  # 3-byte
            out += data[pos:pos + 3]; pos += 3
        else:
            raise ValueError("unknown cp tag %d at %d" % (tag, pos - 1))
        i += 1
    out += data[pos:]
    return bytes(out)


if __name__ == "__main__":
    src, dst = sys.argv[1], sys.argv[2]
    open(dst, "wb").write(rewrite_class(open(src, "rb").read()))
