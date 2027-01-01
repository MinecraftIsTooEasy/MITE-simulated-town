import struct, sys

src, dst = sys.argv[1], sys.argv[2]
data = bytearray(open(src, 'rb').read())
magic, minor, major, cp_count = struct.unpack_from('>IHHH', data, 0)
assert magic == 0xCAFEBABE

pos = 10
cp = [None] * cp_count
i = 1
while i < cp_count:
    tag = data[pos]; pos += 1
    if tag == 1:
        n = struct.unpack_from('>H', data, pos)[0]; pos += 2
        cp[i] = ('Utf8', data[pos:pos + n].decode('utf-8', 'replace')); pos += n
    elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
        cp[i] = (tag, struct.unpack_from('>I', data, pos)[0]); pos += 4
    elif tag in (5, 6):
        cp[i] = (tag, struct.unpack_from('>Q', data, pos)[0]); pos += 8; i += 1
    elif tag in (7, 8, 16, 19, 20):
        cp[i] = (tag, struct.unpack_from('>H', data, pos)[0]); pos += 2
    elif tag == 15:
        cp[i] = (tag, data[pos], struct.unpack_from('>H', data, pos + 1)[0]); pos += 3
    else:
        raise ValueError('unknown constant pool tag %d' % tag)
    i += 1

def utf8(s):
    b = s.encode('utf-8')
    return b'\x01' + struct.pack('>H', len(b)) + b

extra = bytearray()
next_idx = cp_count
idx_cls_s = next_idx; extra += utf8('com/trhsy/sim/config/SimFlConfig'); next_idx += 1
idx_reg = next_idx; extra += utf8('register'); next_idx += 1
idx_desc = next_idx; extra += utf8('()V'); next_idx += 1
idx_cls = next_idx; extra += b'\x07' + struct.pack('>H', idx_cls_s); next_idx += 1
idx_nat = next_idx; extra += b'\x0c' + struct.pack('>HH', idx_reg, idx_desc); next_idx += 1
idx_ref = next_idx; extra += b'\x0a' + struct.pack('>HH', idx_cls, idx_nat); next_idx += 1

data[pos:pos] = extra
struct.pack_into('>H', data, 8, next_idx)
pos += len(extra)

# skip interfaces
access, this_cls, super_cls, if_count = struct.unpack_from('>HHHH', data, pos)
pos += 8 + 2 * if_count

def skip_attributes(p):
    cnt = struct.unpack_from('>H', data, p)[0]; p += 2
    for _ in range(cnt):
        name_idx, length = struct.unpack_from('>HI', data, p)
        p += 6 + length
    return p

field_count = struct.unpack_from('>H', data, pos)[0]; pos += 2
for _ in range(field_count):
    pos += 6
    pos = skip_attributes(pos)

method_count = struct.unpack_from('>H', data, pos)[0]; pos += 2
code_pos = None
for _ in range(method_count):
    acc, name_idx, desc_idx, attr_count = struct.unpack_from('>HHHH', data, pos)
    pos += 8
    name = cp[name_idx][1]
    desc = cp[desc_idx][1]
    ap = pos
    for _ in range(attr_count):
        a_name_idx, a_len = struct.unpack_from('>HI', data, ap)
        a_name = cp[a_name_idx][1]
        if name == 'onInitializeClient' and desc == '()V' and a_name == 'Code':
            code_pos = ap + 6 + 8  # attr header(6) + max_stack(2)+max_locals(2)+code_length(4)
            code_len = struct.unpack_from('>I', data, ap + 6 + 4)[0]
        ap += 6 + a_len
    pos = ap

assert code_pos is not None
code = data[code_pos:code_pos + code_len]
assert code[10] == 0x12 and cp[cp[code[11]][1]][1] == 'fi.dy.masa.malilib.config.SimpleConfigs'
assert code[19] == 0xa7 and 19 + struct.unpack_from('>h', code, 20)[0] == 33
assert code[22] == 0x4c

# Replace ManyLib probe (10..22) with SimFlConfig.register() + NOP padding,
# and erase the now-unreachable ManyLib warning handler (22..33).
patch = b'\xb8' + struct.pack('>H', idx_ref) + b'\x00' * (22 - 10 - 3)
data[code_pos + 10:code_pos + 22] = patch
data[code_pos + 22:code_pos + 33] = b'\x00' * 11

# Remove the exception table entry from=10 to=19 handler=22
exc_count_pos = code_pos + code_len
assert struct.unpack_from('>H', data, exc_count_pos)[0] == 1
start_pc, end_pc, handler_pc, catch_type = struct.unpack_from('>HHHH', data, exc_count_pos + 2)
assert (start_pc, end_pc, handler_pc) == (10, 19, 22) and cp[cp[catch_type][1]][1].endswith('java/lang/Throwable')
struct.pack_into('>H', data, exc_count_pos, 0)
# Code attribute_length is at code_pos - 12 (attribute_name_index 2 + length 4 + max_stack 2 + max_locals 2 + code_length 4 = 14)
attr_len_pos = code_pos - 12
struct.pack_into('>I', data, attr_len_pos, struct.unpack_from('>I', data, attr_len_pos)[0] - 8)
del data[exc_count_pos + 2:exc_count_pos + 2 + 8]

open(dst, 'wb').write(data)
print('PATCHED', dst, 'len', len(data), 'methodref', idx_ref)
