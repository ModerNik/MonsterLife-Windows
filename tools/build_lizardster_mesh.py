"""Build the fan-made paper meshes for the Windows host. Requires no game files."""

import gzip
import math
import struct
import sys
from math import cos, pi, sin, sqrt
from pathlib import Path

parts = {}
blue = "345ab6"
dark = "172b61"
cobalt = "23439c"
rim = "7396eb"
gold = "ffac21"
orange = "e66512"
ivory = "ffefbc"
black = "120f24"
red = "e4354b"


def sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def mul(a, k):
    return tuple(x * k for x in a)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def unit(a):
    return mul(a, 1 / sqrt(sum(v * v for v in a)))


def part(name, pivot, parent=None):
    global current
    current = name
    parts[name] = (pivot, parent, [])


def tri(a, b, c, m):
    n = cross(sub(b, a), sub(c, a))
    if sum(i * i for i in n) < 1e-12:
        return
    n = unit(n)
    parts[current][2].append((a, b, c, n, m))


def face(v, m):
    for i in range(1, len(v) - 1):
        tri(v[0], v[i], v[i + 1], m)


def bridge(a, b, m):
    for j in range(len(a)):
        i = (j + 1) % len(a)
        face([a[j], b[j], b[i], a[i]], m)


def shell(rings, m):
    # Horizontal rings, slightly clipped paper corners.
    rows = []
    for y, x, z, w, l, t in rings:
        rows.append(
            [
                (x + w * dx, y, z + l * dz)
                for dx, dz in [
                    (1, t),
                    (t, 1),
                    (-t, 1),
                    (-1, t),
                    (-1, -t),
                    (-t, -1),
                    (t, -1),
                    (1, -t),
                ]
            ]
        )
    face(rows[0], m)
    for a, b in zip(rows, rows[1:]):
        bridge(a, b, m)
    face(rows[-1][::-1], m)


def rod(a, b, r, s, m, k=6):
    n = unit(sub(b, a))
    u = unit(cross(n, (0, 1, 0) if abs(n[1]) < 0.91 else (0, 0, 1)))
    v = cross(n, u)

    def loop(p, w):
        return [
            add(p, add(mul(u, w * cos(2 * pi * i / k)), mul(v, w * sin(2 * pi * i / k))))
            for i in range(k)
        ]

    A = loop(a, r)
    B = loop(b, s)
    face(A[::-1], m)
    face(B, m)
    bridge(B, A, m)


def jewel(p, n, r, m, th=0.017, k=12):
    n = unit(n)
    rod(p, add(p, mul(n, th)), r, r * 0.96, m, k)


def eye(p, n, r):
    n = unit(n)
    for t, w, c in [
        (0, 1.06, dark),
        (0.08, 1, gold),
        (0.16, 0.86, ivory),
        (0.24, 0.78, "8a411d"),
        (0.32, 0.64, black),
    ]:
        jewel(add(p, mul(n, r * t)), n, r * w, c, 0.095 * r, 16)
    u = unit(cross((0, 1, 0), n))
    for x, y, w in [(-0.23, 0.31, 0.19), (0.29, -0.30, 0.08)]:
        jewel(
            add(add(add(p, mul(n, 0.43 * r)), mul(u, r * x)), (0, y * r, 0)),
            n,
            w * r,
            "ffffff",
            0.012,
            9,
        )


def tongue(y, z, length, parent):
    part("fork", (0, y, z), parent)
    a = (0, y, z)
    b = (0.025, y - length * 0.55, z + length * 0.23)
    rod(a, b, 0.041, 0.045, red, 4)
    for s in (-1, 1):
        rod(b, (s * length * 0.25, y - length, z + length * 0.32), 0.039, 0.003, red, 4)


def adult():
    part("body", (0, 0.62, 0))
    shell(
        [
            (0.25, 0, -0.04, 0.29, 0.26, 0.72),
            (0.52, 0, 0.01, 0.33, 0.28, 0.72),
            (0.96, 0, 0.04, 0.24, 0.21, 0.7),
            (1.13, 0, 0.02, 0.22, 0.17, 0.7),
        ],
        cobalt,
    )
    for i, (a, b, z, q, w) in enumerate(
        [
            (0.30, 0.49, 0.253, 0.317, 0.205),
            (0.51, 0.70, 0.319, 0.307, 0.204),
            (0.72, 0.91, 0.303, 0.277, 0.182),
            (0.93, 1.03, 0.273, 0.244, 0.158),
        ]
    ):
        face(
            [(-w, a, z), (w, a, z), (w * 0.85, b, q), (-w * 0.85, b, q)],
            ["df7316", "f79a20", "ffb736", "ffce5a"][i],
        )
    for s, side in [(-1, "lt"), (1, "rt")]:
        part(side + "_leg", (s * 0.18, 0.37, -0.03), "body")
        rod((s * 0.17, 0.37, -0.03), (s * 0.22, 0.09, 0.01), 0.115, 0.079, dark)
        shell(
            [(0, s * 0.23, 0.07, 0.117, 0.158, 0.67), (0.12, s * 0.21, 0.047, 0.09, 0.11, 0.75)],
            cobalt,
        )
        for j in (-1, 1):
            rod(
                (s * 0.23 + j * 0.043, 0.038, 0.191),
                (s * 0.23 + j * 0.052, 0.011, 0.269),
                0.032,
                0.001,
                ivory,
                4,
            )
        part(side + "_arm", (s * 0.24, 0.82, 0.025), "body")
        rod((s * 0.245, 0.84, 0.02), (s * 0.408, 0.644, 0.085), 0.075, 0.092, blue, 5)
        rod((s * 0.405, 0.65, 0.085), (s * 0.38, 0.55, 0.235), 0.083, 0.066, cobalt, 5)
        for j in (-1, 0, 1):
            rod(
                (s * 0.38 + j * 0.04, 0.558, 0.23),
                (s * 0.38 + j * 0.046, 0.514, 0.303),
                0.026,
                0.001,
                ivory,
                4,
            )
    part("tail", (0, 0.46, -0.21), "body")
    for a, b, r, q in [
        ((0, 0.44, -0.2), (0, 0.29, -0.57), 0.17, 0.134),
        ((0, 0.29, -0.57), (0, 0.39, -0.94), 0.134, 0.092),
        ((0, 0.39, -0.94), (0, 0.525, -1.24), 0.092, 0.004),
    ]:
        rod(a, b, r, q, blue)
    for z, y in [(-0.54, 0.4), (-0.78, 0.435), (-1, 0.476)]:
        rod((0, y, z), (0, y + 0.15, z - 0.12), 0.074, 0.001, gold, 4)
    for s in (-1, 1):
        jewel((s * 0.127, 0.32, -0.61), (s, 0, 0.16), 0.066, orange)
    part("head", (0, 1.10, 0.04), "body")
    shell(
        [
            (1.03, 0, 0.15, 0.469, 0.52, 0.64),
            (1.185, 0, 0.125, 0.53, 0.555, 0.58),
            (1.635, 0, -0.035, 0.50, 0.46, 0.64),
            (1.796, 0, -0.098, 0.345, 0.307, 0.72),
        ],
        blue,
    )
    part("jaw", (0, 1.065, -0.065), "head")
    shell([(0.956, 0, 0.156, 0.373, 0.439, 0.64), (1.023, 0, 0.15, 0.465, 0.518, 0.64)], cobalt)
    rod((-0.30, 1.028, 0.67), (0.30, 1.028, 0.67), 0.016, 0.016, dark, 4)
    tongue(1.026, 0.665, 0.326, "jaw")
    part("mask", (0, 1.36, 0.09), "head")
    for s in (-1, 1):
        eye((s * 0.455, 1.391, 0.426), (s * 0.80, 0.24, 0.57), 0.165)
        jewel((s * 0.509, 1.46, -0.045), (s, 0.07, 0), 0.093, gold)
        jewel((s * 0.528, 1.46, -0.045), (s, 0.07, 0), 0.064, orange)
        jewel((s * 0.536, 1.265, -0.164), (s, 0.05, 0), 0.038, gold)
        jewel((s * 0.16, 1.146, 0.692), (0, 0.27, 1), 0.035, dark)
        rod((s * 0.432, 1.346, -0.403), (s * 0.601, 1.43, -0.606), 0.145, 0.003, orange, 5)
        rod((s * 0.432, 1.595, -0.28), (s * 0.625, 1.76, -0.455), 0.125, 0.002, cobalt, 5)
        rod((s * 0.457, 1.472, 0.18), (s * 0.52, 1.649, 0.221), 0.063, 0.033, rim, 4)
    for j, (y, z, h) in enumerate(
        [
            (1.31, 0.612, 0.13),
            (1.51, 0.492, 0.197),
            (1.70, 0.298, 0.23),
            (1.785, 0.016, 0.248),
            (1.782, -0.269, 0.194),
            (1.626, -0.475, 0.139),
        ]
    ):
        a = (0, y - 0.04, z)
        b = (0, y + h, z - 0.092)
        rod(a, b, 0.117, 0.002, gold if j % 2 else orange, 4)
        face([(-0.096, y, z), (0.096, y, z), b], gold)


def baby():
    part("body", (0, 0.55, 0))
    shell(
        [
            (0.08, 0, 0, 0.519, 0.488, 0.89),
            (0.15, 0, 0, 0.584, 0.55, 0.89),
            (1.094, 0, 0, 0.584, 0.55, 0.89),
            (1.165, 0, 0, 0.52, 0.491, 0.89),
        ],
        "547ee0",
    )
    for s, side in [(-1, "lt"), (1, "rt")]:
        eye((s * 0.246, 0.635, 0.55), (0, 0, 1), 0.155)
        jewel((s * 0.235, 0.356, 0.55), (0, 0, 1), 0.063, gold)
        jewel((s * 0.58, 0.67, -0.043), (s, 0, 0), 0.245, orange)
        jewel((s * 0.601, 0.67, -0.043), (s, 0, 0), 0.210, gold)
        jewel((s * 0.056, 0.478, 0.552), (0, 0, 1), 0.038, orange)
        jewel((s * 0.056, 0.478, 0.572), (0, 0, 1), 0.023, dark)
        rod((s * 0.158, 0.85, 0.577), (s * 0.248, 0.867, 0.577), 0.021, 0.009, dark, 4)
        rod((s * 0.142, 0.318, 0.568), (0, 0.267, 0.568), 0.014, 0.014, dark, 5)
        rod((s * 0.31, 0.105, 0), (s * 0.32, 0.02, 0.064), 0.092, 0.092, cobalt)
        part(side + "_arm", (s * 0.561, 0.364, 0), "body")
        rod((s * 0.561, 0.364, 0), (s * 0.792, 0.265, 0.123), 0.092, 0.003, "7393f4", 4)
    part("crest", (0, 1, 0.39), "body")
    jewel((0, 0.93, 0.55), (0, 0, 1), 0.078, gold)
    rod((0, 1.10, 0.437), (0, 1.338, 0.28), 0.145, 0.001, gold, 5)
    tongue(0.265, 0.578, 0.149, "body")


def model_faces(builder):
    # Preserve the original study's pivot-local single precision coordinates.
    parts.clear()
    builder()

    def f32(vec):
        return struct.unpack("<3f", struct.pack("<3f", *vec))

    def visit(key, t):
        pivot, parent, faces = parts[key]
        t = add(t, sub(pivot, parts[parent][0]) if parent else pivot)
        for a, b, c, n, rgb in faces:
            yield (
                key,
                [add(t, f32(sub(v, pivot))) for v in (a, b, c)],
                f32(n),
                tuple(bytes.fromhex(rgb)),
            )
        for child, (_, owner, _) in parts.items():
            if owner == key:
                yield from visit(child, t)

    return list(visit("body", (0, 0, 0)))


def pack(f, *v):
    return struct.pack("<" + f, *v)


def put(data, p, f, *v):
    struct.pack_into("<" + f, data, p, *v)


def rigid(name, x, y, z, baby):
    if baby:
        if name.endswith("_arm") and abs(x) > 0.46 and y < 0.49:
            return 1 if x > 0 else 2
        if name != "crest" and z > 0.55 and y > 0.814 and abs(x) > 0.08:
            return 4 if x > 0 else 3
        return 0
    if name == "tail":
        return 1
    if name.endswith("_leg"):
        return 10 if x > 0 else 11
    if name.endswith("_arm"):
        return 2 if x > 0 else 3
    if name in ("jaw", "fork"):
        return 5
    if name in ("head", "mask"):
        return 4
    if name == "body":
        return 0
    raise ValueError(name)


def material(colors):
    # Constant-color ETC1 tiles preserve the GLB's per-face paper colors. The
    # mirrored rows make them independent of the platform's vertical UV origin.
    palette = sorted(colors)
    assert len(palette) <= 32
    lookup = {c: (((i % 8) + 0.5) / 8, ((i // 8) + 0.5) / 8) for i, c in enumerate(palette)}
    size = 256
    parts = []
    for level in range(9):
        n = max(1, (size >> level) // 4)
        raw = bytearray()
        for y in range(n):
            for x in range(n):
                k = min(y, n - 1 - y) * 8 // n * 8 + x * 8 // n
                rgb = palette[k % len(palette)]
                raw += bytes([max(0, min(15, round((c - 2) / 17))) * 17 for c in rgb]) + bytes(5)
        parts.append(pack("I", len(raw)) + raw)
    return lookup, b"\xabKTX 11\xbb\r\n\x1a\n" + pack(
        "13I", 0x04030201, 0, 1, 0, 0x8D64, 0x1907, size, size, 0, 0, 1, len(parts), 0
    ) + b"".join(parts)


def geometry(faces, baby, stage, uv):
    verts = []
    joint = []
    idx = []
    seen = {}
    # Y is up, facing +Z. Keep the shoulder, jaw and foot pivots in reference space.
    scale = (0.346, 0.34, 0.36) if baby else (0.53, 0.456, 0.48)
    for name, pts, n, c in faces:
        x, y, z = tuple(sum(row) / 3 for row in zip(*pts))
        bone = rigid(name, x, y, z, baby)
        # On the adult, attach whole paired crests to the eyebrow and cheek controls.
        if not baby and name == "mask":
            bone = 4
            if bytes(c).hex() == "7396eb":
                bone = 7 if x > 0 else 6
            if bytes(c).hex() in ("23439c", "e66512") and abs(x) > 0.30 and z < -0.183:
                bone = 9 if x > 0 else 8
        normal = [a / s for a, s in zip(n, scale)]
        length = math.sqrt(sum(t * t for t in normal))
        for pt in pts:
            v = [a * s for a, s in zip(pt, scale)]
            if not baby:
                if name == "tail":
                    v[2] = (v[2] + 0.1008) * (0.76 + 0.08 * (stage - 1)) - 0.1008
                if name == "mask" and pt[1] > 1.79:
                    v[1] -= (3 - stage) * 0.027
            # Preserve crisp paper facets and weld only matching attribute tuples.
            v = tuple(v + [t / length for t in normal] + list(uv[c]))
            key = (v, bone)
            if key not in seen:
                seen[key] = len(verts)
                verts.append(v)
                joint.append(bone)
            idx.append(seen[key])
    groups = [(0, len(verts) - 1, idx)]
    # Auxiliary scrolling material passes need the original number of draw groups.
    # The face and mouth are real geometry in group zero. Keep the unused passes
    # on small internal triangles so UV scrolling never crosses palette tiles.
    for i in range(2 if baby else 1):
        start = len(verts)
        for x, y in ((-0.001, 0), (0.001, 0), (0, 0.001)):
            verts.append((x, y + (0.2 if baby else 0.61), 0.0, 0.0, 0.0, 1.0, 0.0625, 0.0625))
            joint.append(0 if baby else 4)
        groups.append((start, start + 2, [0, 1, 2]))
    return verts, joint, groups


def palette_map(out_at, counts, groups, joint):
    # CPU skinning maps are relative to each primitive's first vertex.
    buf = bytearray(4 + 8 * len(groups))
    put(buf, 0, "I", 2)
    fix = []
    for i, (start, end, idx) in enumerate(groups):
        off = 4 + i * 8
        n = counts[i]
        put(buf, off, "II", n, out_at + len(buf))
        fix.append(off + 4)
        table = len(buf)
        buf.extend(bytes(n * 8))
        grouped = [[] for _ in range(n)]
        for j in range(start, end + 1):
            grouped[joint[j]].append(j - start)
        for k, ids in enumerate(grouped):
            off = table + 8 * k
            put(buf, off, "II", len(ids), out_at + len(buf))
            fix.append(off + 4)
            for idx in ids:
                buf.extend(pack("fI", 1.0, idx))
    return buf, fix


def build():
    small, full = model_faces(baby), model_faces(adult)
    uv, texture = material({c for *_, c in small + full})
    data = bytearray(b"PPR1" + pack("I", len(texture)) + texture)
    for stage in range(4):
        infant = stage == 0
        verts, bones, groups = geometry(small if infant else full, infant, stage, uv)
        widths = [5, 1, 1] if infant else [12, 5]
        if sorted(set(bones)) != list(range(widths[0])) or len(verts) > 65535:
            raise ValueError("Incomplete rig")
        data.extend(pack("I", len(verts)))
        for v, bone in zip(verts, bones):
            data.extend(pack("3d5fI", *v, bone))
        for first, last, idx in groups:
            data.extend(pack("3I", first, last, len(idx)))
            data.extend(pack(f"{len(idx)}H", *idx))
        table, pointers = palette_map(0, widths, groups, bones)
        data.extend(pack("2I", len(table), len(pointers)))
        data.extend(table)
        data.extend(pack(f"{len(pointers)}I", *pointers))
    return gzip.compress(bytes(data), mtime=0)


if __name__ == "__main__":
    target = Path(sys.argv[1])
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(build())
