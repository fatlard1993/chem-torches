#!/usr/bin/env python3
"""Generate Chem Torches' art: the colour layer on campfires, torches and fire, the grey flames it
wears, the coloured torches' sprites, and the icon. Everything is cut from the vanilla jar.

**The colour layer.** A fed fire is a vanilla block painted per position by Pandorical, and a tint
multiplies: laid over vanilla's orange, most colours come out muddy, blue near black. So each model
here is vanilla's own, unchanged, plus a copy of every face that shows flame, pushed a hair outward
along its normal, wearing a grey flame and the tint. An unpainted block's tint is a colour with no
alpha, which the cutout shader throws away, so a plain fire draws vanilla's flame and nothing else.
A painted one draws its colour in front, the orange hidden behind the same flame shape.

**The grey flames.** Each pixel's luminance, scaled so the brightest is white, keeps vanilla's
shading: a bright core and darker licks at the edges, in whatever colour the fire was fed. An
animated flame keeps vanilla's frame timing, so the grey flickers in step with the orange behind
it. The torch's grey keeps only the flame at the top; its stick stays the stick.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow, the
same script generated art approach as the rest of the suite. Deterministic:
re-running produces identical bytes.

Usage: python3 generate_assets.py [path/to/minecraft.jar]
"""

import glob
import json
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OURS = "chem-torches-justfatlard"
ASSETS = os.path.join(HERE, "src/main/resources/assets", OURS)
VANILLA_MODELS = os.path.join(HERE, "src/main/resources/assets/minecraft/models/block")

# Additive.java's colours, red to violet, the order a spectrum reads in. Copper has no torch of
# its own: vanilla's copper torch is the green one.
SPECTRUM = [
    ("strontium", 0xE8132F),
    ("calcium", 0xFF5A2E),
    ("sodium", 0xFFD21F),
    ("copper", 0x3FE08A),
    ("sulfur", 0x3D7DFF),
    ("potassium", 0xC58CFF),
]
TORCHES = [(name, colour) for name, colour in SPECTRUM if name != "copper"]

# Which vanilla models get a colour layer, and how far it stands in front, in model pixels: enough
# that depth never fights over which face is nearer, too little to see the gap. The torch's is
# smaller, since a torch is two pixels thick and a wider gap would fatten its flame.
LAYERED = {
    "campfire": 0.25,
    "torch": 0.1,
    "wall_torch": 0.1,
    **{"fire_%s%d" % (kind, n): 0.25
       for kind in ("floor", "side", "side_alt", "up", "up_alt") for n in (0, 1)},
}
# The vanilla textures that show flame, and so get a layer.
FLAMES = {"campfire_fire", "torch", "fire_0", "fire_1"}

NORMALS = {"north": (2, -1), "south": (2, 1), "west": (0, -1), "east": (0, 1),
           "down": (1, -1), "up": (1, 1)}

_JAR = None


def minecraft_version():
    """The version this mod targets, so the sprite is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    # For greyscale and truecolour a tRNS chunk names one colour as the transparent one. Vanilla's
    # flint and steel is exactly that: an 8-bit grey with black keyed out, and read without the
    # key every one of its empty pixels came back as solid black.
    grey_key = struct.unpack(">H", trns)[0] if trns and ctype == 0 else None
    rgb_key = struct.unpack(">HHH", trns) if trns and ctype == 2 else None
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 0 if value == grey_key else 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                rgb = (out[i], out[i + 1], out[i + 2])
                row.append(rgb + (0 if rgb == rgb_key else 255,))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 0 if out[i] == grey_key else 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def luminance(px):
    return 0.2126 * px[0] + 0.7152 * px[1] + 0.0722 * px[2]


def is_flame(px, hottest=153):
    """Orange to pale yellow, none of the browns of logs and sticks: a torch's stick runs as red
    as 159, so the torch asks for a hotter red than the campfire item needs."""
    r, g, b, a = px
    if not a:
        return False
    if r > 230 and g > 200:
        return True
    hi, lo = max(r, g, b), min(r, g, b)
    return r == hi and r > hottest and (hi - lo) / hi > 0.35 and b < g


def grey(texture, keep=lambda px: True):
    """Each kept pixel its luminance, the brightest set to white; the rest clear."""
    brightest = max(luminance(px) for row in texture for px in row if px[3] and keep(px))
    return [[(v, v, v, px[3]) if px[3] and keep(px) else (0, 0, 0, 0)
             for px in row for v in [round(luminance(px) / brightest * 255)]]
            for row in texture]


def painted(texture, colour_at, keep):
    """The texture with every kept pixel's brightness laid over the colour colour_at(x) gives."""
    flame = [(x, y) for y, row in enumerate(texture) for x, px in enumerate(row) if keep(px)]
    brightest = max(luminance(texture[y][x]) for x, y in flame)
    out = [list(row) for row in texture]
    for x, y in flame:
        colour = colour_at(x, flame)
        v = luminance(texture[y][x]) / brightest
        out[y][x] = tuple(round(v * ((colour >> s) & 0xFF)) for s in (16, 8, 0)) + (255,)
    return out


def scaled(pixels, scale):
    return [[px for px in row for _ in range(scale)] for row in pixels for _ in range(scale)]


def build_icon():
    """Vanilla's campfire item with its flame in stripes, one for each colour a fire can be fed."""
    def stripe(x, flame):
        left = min(fx for fx, _ in flame)
        width = max(fx for fx, _ in flame) - left + 1
        return SPECTRUM[min(len(SPECTRUM) - 1, (x - left) * len(SPECTRUM) // width)][1]
    return scaled(painted(vanilla("item/campfire.png"), stripe, is_flame), 8)


def vanilla_bytes(path):
    with zipfile.ZipFile(find_jar()) as jar:
        return jar.read("assets/minecraft/" + path)


# Textures that are all flame. A torch's is its stick too, so its own faces stay whatever is painted.
FLAME_ONLY = {"campfire_fire", "fire_0", "fire_1"}


def colour_layer(elements, gap):
    """A copy of every flame face, alone in an element pushed `gap` out along its normal."""
    layer = []
    for element in elements:
        for direction, face in element["faces"].items():
            if face["texture"] != "#flame_source":
                continue
            copy = json.loads(json.dumps(element))
            face = {k: v for k, v in face.items() if k != "cullface"}
            copy["faces"] = {direction: dict(face, texture="#flame", tintindex=0)}
            axis, sign = NORMALS[direction]
            copy["from"][axis] += sign * gap
            copy["to"][axis] += sign * gap
            layer.append(copy)
    return layer


def build_model(name, gap):
    """Vanilla's model, its template's elements written out with the colour layer added."""
    model = json.loads(vanilla_bytes("models/block/%s.json" % name))
    template = json.loads(vanilla_bytes("models/block/%s.json" % model["parent"].split("/")[-1]))
    textures = dict(model["textures"])
    variables = [v for v, t in textures.items() if t.split("/")[-1] in FLAMES]
    assert len(variables) == 1, "%s: no single flame texture in %s" % (name, textures)
    source = variables[0]
    textures["flame"] = "%s:block/%s_grey" % (OURS, textures[source].split("/")[-1])
    elements = json.loads(json.dumps(template["elements"]).replace('"#%s"' % source, '"#flame_source"'))
    layer = colour_layer(elements, gap)
    assert layer, "%s: no flame faces" % name
    elements = json.loads(json.dumps(elements).replace('"#flame_source"', '"#%s"' % source))
    if textures[source].split("/")[-1] in FLAME_ONLY:
        # Pandorical's unpainted look: left out where a colour is painted, so none of vanilla's
        # orange shows where the crossed planes of the coloured layer meet.
        for element in elements:
            for face in element["faces"].values():
                if face["texture"] == "#" + source:
                    face["tintindex"] = 1
    return dict(model, textures=textures, elements=elements + layer)


def write_json(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as out:
        json.dump(value, out, indent="\t")
        out.write("\n")
    print("wrote %s" % path)


if __name__ == "__main__":
    for name, gap in LAYERED.items():
        write_json(os.path.join(VANILLA_MODELS, name + ".json"), build_model(name, gap))

    blocks = os.path.join(ASSETS, "textures/block")
    for name in ("campfire_fire", "fire_0", "fire_1"):
        write_png(os.path.join(blocks, name + "_grey.png"), grey(vanilla("block/%s.png" % name)))
        with open(os.path.join(blocks, name + "_grey.png.mcmeta"), "wb") as out:
            out.write(vanilla_bytes("textures/block/%s.png.mcmeta" % name))
    # The particles a coloured torch or campfire gives off, grey for Pandorical to colour: it
    # swaps a tinted particle onto <sprite>_grey, and vanilla's particle atlas takes in every
    # texture under textures/particle.
    particles = os.path.join(HERE, "src/main/resources/assets/minecraft/textures/particle")
    for name in ("flame", "lava"):
        write_png(os.path.join(particles, name + "_grey.png"), grey(vanilla("particle/%s.png" % name)))
    torch = vanilla("block/torch.png")
    hot = lambda px: is_flame(px, hottest=200)
    write_png(os.path.join(blocks, "torch_grey.png"), grey(torch, hot))

    for name, colour in TORCHES:
        item = name + "_torch"
        write_png(os.path.join(ASSETS, "textures/item", item + ".png"),
                  painted(torch, lambda x, flame, c=colour: c, hot))
        write_json(os.path.join(ASSETS, "models/item", item + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/%s" % (OURS, item)}})
        write_json(os.path.join(ASSETS, "items", item + ".json"),
                   {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (OURS, item)}})

    write_png(os.path.join(ASSETS, "icon.png"), build_icon())
