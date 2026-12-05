"""Build the pastel cat suit OBJ, pixel atlas and inventory sprites (requires Pillow)."""

from bisect import bisect_right
from math import cos, hypot, sin, tau
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/elinarcurios"
SIZE = 256
BLUE = "#516bb0"
BLUE_LIGHT = "#637fc3"
BLUE_DARK = "#425993"
NAVY = "#282d4d"
PINK = "#e466a1"
PINK_LIGHT = "#f47fb4"
PINK_DARK = "#ab4677"
CREAM = "#ead4b0"
CREAM_LIGHT = "#fff0d2"
CREAM_DARK = "#b4a384"
THREAD = "#49385f"

TORSO_SEAM = ((7, 0), (10, 20), (12, 28), (12, 38), (9, 47), (6, 53), (5, 63))

# Lateral position as a fraction of tape width, then half-length in tooth pitches.
# Within the interlocking zone, mirrored half-lengths sum to .92. This leaves a
# real gap between a rounded head and each of the opposing teeth forming its pocket.
ZIPPER_TOOTH_PROFILE = (
    (-.46, .63), (-.447, .73), (-.423, .81), (-.38, .84), (-.30, .84), (-.26, .81),
    (-.24, .77), (-.22, .60), (-.195, .41), (-.165, .29), (-.135, .23),
    (-.105, .22), (-.075, .26), (-.05, .32), (-.025, .40), (0, .46),
    (.025, .52), (.05, .60), (.075, .66), (.105, .70), (.135, .69),
    (.165, .63), (.195, .51), (.22, .32), (.24, .15),
)

# Corresponding outlines of the finger hole and cat silhouette, traced down the left cheek.
CAT_OUTLINE = (
    (-4.45, .15), (-4.15, 2.35), (-4.55, 4.0), (-4.45, 5.75),
    (-3.5, 7.2), (-1.85, 7.8), (1.85, 7.8), (3.5, 7.2),
    (4.45, 5.75), (4.55, 4.0), (4.15, 2.35), (4.45, .15),
    (3.75, .15), (2.25, 1.72), (-2.25, 1.72), (-3.75, .15),
)
CAT_HOLE = (
    (-2.56, 2.85), (-2.89, 3.32), (-3.00, 4.03), (-2.89, 4.99),
    (-2.27, 5.83), (-1.38, 6.17), (1.38, 6.17), (2.27, 5.83),
    (2.89, 4.99), (3.00, 4.03), (2.89, 3.32), (2.56, 2.85),
    (2.07, 2.61), (1.29, 2.61), (-1.29, 2.61), (-2.07, 2.61),
)

# Four toes and one palm pad, with the toes pointing towards negative v.
PAW_TOES = (
    (-.76, -.60, .225, .265), (-.27, -.85, .235, .290),
    (.26, -.87, .235, .285), (.76, -.61, .225, .270),
)
PAW_PALM = (
    (-.58, -.37), (-.69, -.19), (-.62, .10), (-.40, .34), (-.21, .56),
    (.03, .60), (.23, .41), (.51, .30), (.69, .12), (.72, -.09),
    (.58, -.33), (.32, -.34), (.11, -.24), (-.13, -.30), (-.34, -.43),
)

# A wide round toe that flattens gradually towards the sides of the boot.
TOE_BANDS = (
    (0, .59), (.07, .33), (.17, .15), (.32, .038), (.50, 0),
    (.68, .038), (.83, .15), (.93, .33), (1, .59),
)
TOE_UVS = tuple((a[0], b[0]) for a, b in zip(TOE_BANDS, TOE_BANDS[1:]))

# The hand silhouette is one mitten, with a continuous rounded fingertip.
MITTEN = (
    (-1.91, 8.36), (-2.15, 8.72), (-2.26, 9.29), (-2.28, 9.92),
    (-2.18, 10.56), (-1.89, 11.03), (-1.40, 11.37), (-.73, 11.55),
    (0, 11.60), (.73, 11.55), (1.40, 11.37), (1.89, 11.03),
    (2.18, 10.56), (2.28, 9.92), (2.26, 9.29), (2.15, 8.72), (1.91, 8.36),
)


class Atlas:
    def __init__(self):
        self.image = Image.new("RGBA", (SIZE, SIZE))
        self.x = self.y = 1
        self.row_height = 0

    def add(self, image):
        # Duplicated edges keep neighbouring colours out of the mip levels.
        w, h = image.size
        if self.x + w + 3 > SIZE:
            self.x = 1
            self.y += self.row_height
            self.row_height = 0
        x, y = self.x, self.y
        assert y + h + 1 < SIZE, "cat suit atlas is full"
        self.image.paste(image, (x, y))
        self.image.paste(image.crop((0, 0, w, 1)), (x, y - 1))
        self.image.paste(image.crop((0, h - 1, w, h)), (x, y + h))
        self.image.paste(image.crop((0, 0, 1, h)), (x - 1, y))
        self.image.paste(image.crop((w - 1, 0, w, h)), (x + w, y))
        self.x += w + 3
        self.row_height = max(self.row_height, h + 3)
        return x, y, w, h


atlas = Atlas()


def patterned(w, h, base, highlight, shadow):
    image = Image.new("RGBA", (w, h), base)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, w - 1, 0), highlight)
    draw.rectangle((0, h - 2, w - 1, h - 1), shadow)
    draw.rectangle((3, 2, w - 4, min(h // 3, 9)), highlight)
    return image


def dotted(draw, points, colour, spacing=4):
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        count = max(1, round(hypot(x1 - x0, y1 - y0) / spacing))
        for i in range(count):
            x = round(x0 + (x1 - x0) * i / count)
            y = round(y0 + (y1 - y0) * i / count)
            draw.line((x, y, x, y + 1), colour)


def torso_face():
    w, h = 48, 64
    image = Image.new("RGBA", (w, h), BLUE)
    draw = ImageDraw.Draw(image)
    edge = TORSO_SEAM
    opposite = [(w - 1 - x, y) for x, y in edge]
    draw.polygon([(0, 0), *edge, (0, 63)], NAVY)
    draw.polygon([(47, 0), *opposite, (47, 63)], NAVY)
    for seam in (edge, opposite):
        draw.line(seam, PINK, width=3)
        dotted(draw, seam, THREAD)
    draw.rectangle((16, 7, 21, 23), BLUE_LIGHT)
    draw.rectangle((27, 31, 31, 44), BLUE_DARK)
    return atlas.add(image)


def leg_face(outside_right):
    image = Image.new("RGBA", (24, 40), BLUE)
    draw = ImageDraw.Draw(image)
    edge = 5
    draw.rectangle((0, 0, edge - 1, 39), NAVY)
    draw.rectangle((edge - 1, 0, edge + 1, 39), PINK)
    dotted(draw, [(edge, 0), (edge, 40)], THREAD)
    draw.rectangle((7, 9, 10, 23), BLUE_LIGHT)
    draw.rectangle((19, 7, 21, 29), BLUE_DARK)
    if outside_right:
        image = image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    return atlas.add(image)


def visor_face():
    image = Image.new("RGBA", (40, 32))
    draw = ImageDraw.Draw(image)
    # The centre is clear. Only the highlights have coverage in the alpha-tested armour pass.
    draw.line([(1, 8), (1, 2), (7, 2)], "#b8dced")
    draw.line([(35, 29), (38, 29), (38, 24)], "#a2c5dd")
    draw.line([(3, 7), (3, 4), (5, 4)], "#eaf8ff")
    return atlas.add(image)


FACES = {
    "blue": atlas.add(patterned(16, 16, BLUE, BLUE_LIGHT, BLUE_DARK)),
    "pink": atlas.add(patterned(16, 16, PINK, PINK_LIGHT, PINK_DARK)),
    "ivory": atlas.add(patterned(12, 12, CREAM, CREAM_LIGHT, CREAM_DARK)),
    "navy": atlas.add(patterned(12, 12, NAVY, "#383e60", "#22273f")),
    "sole_white": atlas.add(patterned(12, 12, "#f5f5f7", "#ffffff", "#d3d8e1")),
    "sole_edge": atlas.add(Image.new("RGBA", (3, 3), "#e8edf5")),
    "tape": atlas.add(patterned(8, 16, "#303653", "#39405c", "#262b44")),
    "zip_white": atlas.add(Image.new("RGBA", (4, 4), "#f4f6fc")),
    "zip_edge": atlas.add(Image.new("RGBA", (4, 4), "#ffffff")),
    "zip_shadow": atlas.add(Image.new("RGBA", (4, 4), "#c5cedd")),
    "bevel": atlas.add(Image.new("RGBA", (3, 3), CREAM_LIGHT)),
    "ear_white": atlas.add(Image.new("RGBA", (3, 3), "#fff7e9")),
    "blue_edge": atlas.add(Image.new("RGBA", (3, 3), "#7896d1")),
    "pink_edge": atlas.add(Image.new("RGBA", (3, 3), PINK_LIGHT)),
    "paw_pink": atlas.add(Image.new("RGBA", (3, 3), "#f58cb7")),
    "paw_pink_edge": atlas.add(Image.new("RGBA", (3, 3), "#ffc2d6")),
    "torso": torso_face(),
    "leg_left": leg_face(False),
    "leg_right": leg_face(True),
    "glass": visor_face(),
    "thread": atlas.add(Image.new("RGBA", (3, 3), THREAD)),
}


class Mesh:
    def __init__(self):
        self.points = []
        self.uvs = []
        self.faces = []

    def group(self, name):
        self.faces.append(f"g {name}")

    def face(self, points, material, *, bounds=(0, 0, 1, 1), uv=None):
        x, y, w, h = FACES[material]
        # UVs use OBJ's bottom-left origin. Start at image top left.
        if uv is None:
            u0, v0, u1, v1 = bounds
            uv = ((u0, v0), (u0, v1), (u1, v1), (u1, v0))
        first = len(self.points) + 1
        self.points.extend(points)
        self.uvs.extend(((x + .5 + u * (w - 1)) / SIZE, 1 - (y + .5 + v * (h - 1)) / SIZE)
                        for u, v in uv)
        self.faces.append("f " + " ".join(f"{i}/{i}" for i in range(first, first + 4)))

    def ring(self, outer, inner, material, *, reverse=False):
        for i in range(len(outer)):
            j = (i + 1) % len(outer)
            quad = (outer[i], outer[j], inner[j], inner[i])
            self.face(quad[::-1] if reverse else quad, material)

    def cap(self, outline, material, *, reverse=False):
        centre = tuple(sum(p[k] for p in outline) / len(outline) for k in range(3))
        midpoints = [tuple((a + b) / 2 for a, b in zip(p, q))
                     for p, q in zip(outline, outline[1:] + outline[:1])]
        spans = [(k, min(p[k] for p in outline), max(p[k] for p in outline)) for k in range(3)]
        planar = [(k, lo, hi - lo) for k, lo, hi in spans if hi > lo]
        assert len(planar) == 2, "a cap must be axis-aligned"
        for i, point in enumerate(outline):
            prev, following = midpoints[i - 1], midpoints[i]
            if reverse:
                prev, following = following, prev
            # Forge derives the normal from the first three vertices. Put the centre
            # first so a cap with straight sections still has a usable normal.
            quad = (centre, prev, point, following)
            self.face(quad, material, uv=[tuple((p[k] - lo) / size for k, lo, size in planar) for p in quad])

    def loft(self, profiles, materials, *, close_top=True, close_bottom=True, outline=None, columns=()):
        """Join chamfered XZ sections without restarting the texture at each cut."""
        outline = outline or section
        first_y, last_y = profiles[0][0], profiles[-1][0]
        for top, bottom in zip(profiles, profiles[1:]):
            a, b = outline(*top), outline(*bottom)
            v0 = (top[0] - first_y) / (last_y - first_y)
            v1 = (bottom[0] - first_y) / (last_y - first_y)
            for i, material in enumerate(materials):
                j = (i + 1) % len(a)
                u0, u1 = columns[i] if i < len(columns) else (0, 1)
                self.face((a[i], b[i], b[j], a[j]), material, bounds=(u0, v0, u1, v1))
        if close_top:
            self.cap(outline(*profiles[0]), materials[0])
        if close_bottom:
            self.cap(outline(*profiles[-1]), materials[0], reverse=True)

    def prism(self, front, back, material, *, sides=None):
        """Two corresponding four-corner outlines, each ordered top-left downwards."""
        surfaces = {
            "front": front,
            "back": back[::-1],
            "left": (back[0], back[1], front[1], front[0]),
            "right": (front[3], front[2], back[2], back[3]),
            "top": (back[0], front[0], front[3], back[3]),
            "bottom": (front[1], back[1], back[2], front[2]),
        }
        for side, points in surfaces.items():
            self.face(points, sides.get(side, material) if sides else material)

    def box(self, x0, y0, z0, x1, y1, z1, material, *, sides=None):
        front = ((x0, y0, z0), (x0, y1, z0), (x1, y1, z0), (x1, y0, z0))
        back = ((x0, y0, z1), (x0, y1, z1), (x1, y1, z1), (x1, y0, z1))
        self.prism(front, back, material, sides=sides)

    def write(self, file):
        lines = ["# Generated by tools/make-cat-suit.py, in vanilla biped joint coordinates."]
        lines += ["v " + " ".join(f"{value:.5f}" for value in point) for point in self.points]
        lines += [f"vt {u:.7f} {v:.7f}" for u, v in self.uvs]
        file.write_text("\n".join(lines + self.faces) + "\n", encoding="ascii", newline="\n")


mesh = Mesh()


def octagon(left, top, right, bottom, corner):
    return ((left + corner, top), (left, top + corner), (left, bottom - corner),
            (left + corner, bottom), (right - corner, bottom), (right, bottom - corner),
            (right, top + corner), (right - corner, top))


def section(y, left, right, front, back, corner):
    # Front is the first band; increasing y points down in Minecraft model space.
    outline = octagon(left, front, right, back, corner)
    return tuple((x, y, z) for x, z in (outline[:1] + outline[:0:-1]))


def toe_roundness(y):
    return max(0, min(1, (y - 9.35) / 1.19))


def toe_height(y, u):
    # Lift only the toe in front of the zipper, blending into the sole at y=11.43.
    crown = max(0, min(.68, (y - 10.16) * 1.44, (11.43 - y) * 1.03))
    return y - crown * 4 * u * (1 - u)


def toe_front(profile, x):
    y, left, right, front, _, corner = profile
    u = max(0, min(1, (x - left - corner) / (right - left - 2 * corner)))
    for (a, offset_a), (b, offset_b) in zip(TOE_BANDS, TOE_BANDS[1:]):
        if a <= u <= b:
            offset = offset_a + (offset_b - offset_a) * (u - a) / (b - a)
            return toe_height(y, u), front + toe_roundness(y) * offset


def boot_section(y, left, right, front, back, corner):
    square = section(y, left, right, front, back, corner)
    rounding = toe_roundness(y)
    toe = tuple((left + corner + (right - left - 2 * corner) * u,
                 toe_height(y, u), front + rounding * offset) for u, offset in TOE_BANDS)
    other = list(square[2:])
    for i in (0, len(other) - 1):
        x, y, z = other[i]
        other[i] = x, y, z + .56 * rounding
    return toe + tuple(other)


def raised_pad(outline, project, height, material, rim_material, *, reverse=False):
    """Extrude the cushion and bevel its upper edge on the palm or outsole."""
    if reverse:
        outline = outline[::-1]
    centre_x = sum(x for x, _ in outline) / len(outline)
    centre_y = sum(y for _, y in outline) / len(outline)
    footprint = tuple(project(x, y, -.05) for x, y in outline)
    shoulder = tuple(project(x, y, height * .58) for x, y in outline)
    crown = tuple(project(centre_x + .86 * (x - centre_x), centre_y + .86 * (y - centre_y), height)
                  for x, y in outline)
    mesh.ring(footprint, shoulder, rim_material)
    mesh.ring(shoulder, crown, rim_material)
    mesh.cap(crown, material)


def ellipse(x, y, rx, ry):
    return tuple((x + rx * cos(-tau * i / 12), y + ry * sin(-tau * i / 12)) for i in range(12))


def paw_outlines():
    palm = []
    for a, b in zip(PAW_PALM, PAW_PALM[1:] + PAW_PALM[:1]):
        palm.extend(tuple(p + (q - p) * t for p, q in zip(a, b)) for t in (.25, .75))
    return tuple(palm), *(ellipse(u, v, rx, ry) for u, v, rx, ry in PAW_TOES)


def paw_print(project, height, material, rim_material, *, reverse=False):
    for i, outline in enumerate(paw_outlines()):
        raised_pad(outline, project, height * (.83 if i else 1), material, rim_material, reverse=reverse)


def inside_outline(x, z, outline):
    intersections = ((right - left) * (z - front) / (back - front) + left
                     for (left, front), (right, back) in zip(outline, outline[1:] + outline[:1])
                     if (front > z) != (back > z))
    return sum(x < x_edge for x_edge in intersections) % 2 == 1


def outsole_tread(section_outline, project, height):
    outline = tuple((x, z) for x, _, z in section_outline)
    cushions = [tuple((project(u, v, 0)[0], project(u, v, 0)[2]) for u, v in pad) for pad in paw_outlines()]
    for row in range(14):
        z = -3.83 + row * .48
        for col in range(9):
            x = -2.12 + col * .48
            dx, dz = (.187, .075) if (row + col) % 2 else (.075, .187)
            samples = tuple((x + sx * (dx + .045), z + sz * (dz + .045))
                            for sx, sz in ((-1, -1), (-1, 1), (1, -1), (1, 1), (0, 0)))
            if all(inside_outline(px, pz, outline) for px, pz in samples) and not any(
                    inside_outline(px, pz, pad) for pad in cushions for px, pz in samples):
                mesh.box(x - dx, height - .02, z - dz, x + dx, height + .071, z + dz, "sole_edge")


def trim(path, width, relief, material, *, front=True, edge_material="pink"):
    """A narrow raised leather strip placed along a continuous centreline."""
    sign = -1 if front else 1

    def rails(offset):
        return [[(x + side * width / 2, y, z + sign * offset) for x, y, z in path]
                for side in (-1, 1)]

    left, right = rails(relief)
    deep_left, deep_right = rails(-.05)
    for i in range(len(path) - 1):
        j = i + 1
        for quad, face_material in (
            ((left[i], left[j], right[j], right[i]), material),
            ((deep_left[i], deep_left[j], left[j], left[i]), edge_material),
            ((right[i], right[j], deep_right[j], deep_right[i]), edge_material),
        ):
            mesh.face(quad if front else quad[::-1], face_material)


def cat_pull(x, y, z, size):
    def outline(points, depth, scale=1):
        return tuple((x + size * px * scale, y + size * (4 + (py - 4) * scale),
                      z - size * depth) for px, py in points)

    outer = outline(CAT_OUTLINE, 1.44)
    inner = outline(CAT_HOLE, 1.44)
    face_outer = outline(CAT_OUTLINE, 1.93, .94)
    face_inner = outline(CAT_HOLE, 1.93, 1.08)
    rear_outer = outline(CAT_OUTLINE, .53)
    rear_inner = outline(CAT_HOLE, .53)
    mesh.ring(outer, rear_outer, "zip_shadow", reverse=True)
    mesh.ring(inner, rear_inner, "zip_shadow")
    mesh.ring(rear_outer, rear_inner, "zip_shadow", reverse=True)
    mesh.ring(outer, face_outer, "zip_edge")
    mesh.ring(face_outer, face_inner, "zip_white")
    mesh.ring(face_inner, inner, "zip_shadow")
    mesh.loft((
        (y - size * 1.38, x - size * 1.3, x + size * 1.3, z - size * .85, z + size * .75, size * .28),
        (y - size * .83, x - size * 1.46, x + size * 1.46, z - size * 1.17, z + size * .80, size * .32),
        (y + size * 1.70, x - size * 1.24, x + size * 1.24, z - size * 1.27, z + size * .60, size * .30),
    ), ("zip_white", "zip_edge", "zip_shadow", "zip_shadow") * 2)


def zipper_tooth(point, centre, pitch, width, height, side):
    """Make a rounded, necked tooth as bevelled geometry in the tape's local coordinates."""
    def rails(layer):
        starts, ends = [], []
        for u, span in ZIPPER_TOOTH_PROFILE:
            # The wide outer mounting lip sits slightly lower than the main moulded tooth.
            lip = max(0, min(1, (u + .46) / .085))
            top = height * (.61 + .39 * lip)
            if layer == "crown":
                u = u * .95 - .006
                span = span * .95 - .021
                relief = top
            elif layer == "rim":
                relief = top - .049
            else:
                relief = .024
            lateral = u * width * side
            starts.append(point(centre - span * pitch, lateral, relief))
            ends.append(point(centre + span * pitch, lateral, relief))
        return starts, ends

    def outline(rails):
        starts, ends = rails
        loop = starts[:1] + ends + starts[:0:-1]
        return loop if side == 1 else loop[::-1]

    starts, ends = crown = rails("crown")
    rim = outline(rails("rim"))
    mesh.ring(outline(rails("base")), rim, "zip_shadow")
    mesh.ring(rim, outline(crown), "zip_edge")
    for start, end, next_start, next_end in zip(starts, ends, starts[1:], ends[1:]):
        quad = (start, end, next_end, next_start)
        mesh.face(quad if side == 1 else quad[::-1], "zip_white")


def tracks(x, path, width, depth, skip=0, *, span=None):
    """Lay the alternating teeth at an even pitch along the full length of the tape."""
    offsets = [0.0]
    segment_normals = []
    for (y0, z0), (y1, z1) in zip(path, path[1:]):
        dy, dz = y1 - y0, z1 - z0
        length = hypot(dy, dz)
        offsets.append(offsets[-1] + length)
        segment_normals.append((dz / length, -dy / length))

    def unit(y, z):
        length = hypot(y, z)
        return y / length, z / length

    normals = [segment_normals[0], *(unit(a + c, b + d)
              for (a, b), (c, d) in zip(segment_normals, segment_normals[1:])), segment_normals[-1]]

    def point(distance, lateral, relief):
        i = min(bisect_right(offsets, distance) - 1, len(path) - 2)
        t = (distance - offsets[i]) / (offsets[i + 1] - offsets[i])
        y0, z0 = path[i]
        y1, z1 = path[i + 1]
        a, b = normals[i]
        c, d = normals[i + 1]
        ny, nz = unit(a + (c - a) * t, b + (d - b) * t)
        return x + lateral, y0 + (y1 - y0) * t + ny * relief, z0 + (z1 - z0) * t + nz * relief

    first, last = span or (0, len(path) - 1)
    half = width / 2
    for start, end in zip(offsets[first:last], offsets[first + 1:last + 1]):
        def tape_face(relief):
            return (point(start, -half, relief), point(end, -half, relief),
                    point(end, half, relief), point(start, half, relief))

        mesh.prism(tape_face(.036), tape_face(-.065), "tape")

    length = offsets[-1]
    end_margin = .88
    count = max(1, round(length / (width * .325) - (2 * end_margin - 1)))
    pitch = length / (count - 1 + 2 * end_margin)
    for index in range(skip, count):
        centre = pitch * (index + end_margin)
        if offsets[first] <= centre < offsets[last]:
            zipper_tooth(point, centre, pitch, width, depth, 1 if index % 2 == 0 else -1)


def helmet():
    mesh.group("Helmet")

    def frame(z, half, top, bottom, chop, centre=0):
        return tuple((x, y, z) for x, y in octagon(centre - half, top, centre + half, bottom, chop))

    # Compound shell, rolled rim and recessed opening around the existing player skin.
    shell_front = frame(-4.63, 4.94, -8.80, .62, .98)
    shell_shoulder = frame(-2.83, 5.03, -9.10, .62, .83)
    shell_back = frame(3.78, 5.01, -8.97, .67, .81)
    rear_bevel = frame(4.61, 4.72, -8.73, .53, .70)
    rear = frame(4.94, 4.39, -8.39, .35, .65)
    for a, b in zip((shell_front, shell_shoulder, shell_back), (shell_shoulder, shell_back, rear_bevel)):
        mesh.ring(a, b, "blue", reverse=True)
    mesh.ring(rear_bevel, rear, "navy", reverse=True)
    mesh.cap(rear, "blue", reverse=True)
    rim_outer = frame(-5.27, 4.85, -8.60, .58, 1.00)
    rim_white = frame(-5.37, 4.53, -8.35, .32, .84)
    rim_inner = frame(-5.41, 4.21, -8.07, .06, .62)
    aperture = frame(-5.02, 4.15, -8.02, .01, .58)
    mesh.ring(shell_front, rim_outer, "pink")
    mesh.ring(rim_outer, rim_white, "pink_edge")
    mesh.ring(rim_white, rim_inner, "ivory")
    mesh.ring(rim_inner, aperture, "navy")
    mesh.face(((-4.15, -8.02, -5.025), (-4.15, .01, -5.025),
               (4.15, .01, -5.025), (4.15, -8.02, -5.025)), "glass")

    for side in (-1, 1):
        # The front of each ear stays on one plane so its insert faces forward.
        ear = []
        for y, centre, half, depth, corner in (
            (-12.21, 4.52, .31, .94, .16), (-11.86, 4.40, .46, 1.24, .22),
            (-11.05, 4.09, .82, 1.62, .28), (-10.08, 3.76, 1.24, 2.06, .36),
            (-9.18, 3.53, 1.55, 2.30, .44), (-8.62, 3.51, 1.58, 2.35, .46),
        ):
            x = side * centre
            ear.append((y, x - half, x + half, -2.71, -2.71 + depth, corner))
        mesh.loft(ear, ("pink", "pink_edge", "pink", "pink") * 2)
        insert_outline = ((4.53, -11.67), (2.55, -9.34), (4.56, -9.34))
        insert_centre = tuple(sum(p[i] for p in insert_outline) / 3 for i in range(2))
        rim = tuple((side * x, y, -2.68) for x, y in insert_outline)
        inset = tuple((side * (insert_centre[0] + (x - insert_centre[0]) * .90),
                       insert_centre[1] + (y - insert_centre[1]) * .90, -2.81)
                      for x, y in insert_outline)
        if side == -1:
            rim, inset = rim[::-1], inset[::-1]
        mesh.ring(rim, inset, "ivory")
        mesh.cap(inset, "ear_white")
        x = side * 4.95
        mesh.loft((
            (-6.24, x - .25, x + .25, -1.82, 1.49, .17),
            (-5.83, x - .44, x + .45, -2.16, 1.82, .30),
            (-2.39, x - .44, x + .45, -2.16, 1.82, .30),
            (-1.99, x - .25, x + .25, -1.82, 1.49, .17),
        ), ("pink", "ivory", "pink", "pink_edge") * 2)


def torso():
    mesh.group("Torso")
    # The waist tapers within the space available around the vanilla torso.
    contours = (
        (4.39, -2.43, 2.40, .52), (4.48, -2.65, 2.57, .57),
        (4.23, -2.46, 2.43, .36), (4.13, -2.31, 2.35, .26),
        (4.18, -2.42, 2.46, .31), (4.23, -2.50, 2.48, .34),
        (4.20, -2.40, 2.39, .35),
    )
    profiles = [(row * 12.06 / 63 - .15, -w, w, front, back, cut)
                for (_, row), (w, front, back, cut) in zip(TORSO_SEAM, contours)]
    mesh.loft(profiles, ("torso", "navy", "navy", "navy") * 2)
    collar_top = -1.00
    mesh.loft((
        (collar_top, -3.46, 3.46, -2.42, 2.42, .51),
        (-.82, -3.67, 3.67, -2.60, 2.60, .54),
        (.24, -3.67, 3.67, -2.60, 2.60, .54),
        (.48, -3.47, 3.47, -2.44, 2.44, .51),
    ), ("blue", "navy", "blue", "navy") * 2)
    for front_side in (True, False):
        for side in (-1, 1):
            piping = [(side * (right - cut) * (1 - tx / 23.5), y, f if front_side else b)
                      for (tx, _), (y, _, right, f, b, cut) in zip(TORSO_SEAM, profiles)]
            trim(piping, .16, .094, "pink_edge", front=front_side)

    # Small raised stitches follow the front V, with the slider tape between its two arms.
    for side in (-1, 1):
        for i in range(5):
            t = i / 5
            trim(((side * (2.44 - 1.36 * t), 9.83 + t * 1.8, -2.52 + t * .09),
                  (side * (2.32 - 1.36 * t), 10.00 + t * 1.8, -2.52 + t * .09)),
                 .09, .046, "thread")

    # Start on the collar's bevel, then continue down its front into the torso tape.
    path = [(collar_top, -2.50), (-.82, -2.68), (.28, -2.69)]
    path.extend((y, f - .077) for y, _, _, f, _, _ in profiles[1:])
    path.extend(((12.03, -2.12), (12.13, -1.76), (12.13, 1.75),
                 (12.03, 2.15), (11.88, 2.48), (10.08, 2.55), (8.85, 2.54), (7.17, 2.46)))
    tracks(0, path, 1.96, .22)
    mesh.box(-1.02, 6.94, 2.41, 1.02, 7.28, 2.74, "zip_white")
    pull_size = .35
    cat_pull(0, collar_top + 1.38 * pull_size, -2.77, pull_size)


def arm(right):
    mesh.group("RightSleeve" if right else "LeftSleeve")
    x = -1.04 if right else 1.04

    def profiles(rows):
        return [(y, x - width, x + width, front, back, corner)
                for y, width, front, back, corner in rows]

    mesh.loft(profiles((
        (-2.47, 1.92, -2.12, 2.14, .48), (-2.16, 2.32, -2.45, 2.47, .54),
        (-1.60, 2.38, -2.52, 2.54, .55), (1.28, 2.33, -2.46, 2.49, .48),
        (2.16, 2.14, -2.24, 2.28, .36),
    )), ("ivory", "bevel", "ivory", "ivory") * 2)
    mesh.loft(profiles((
        (2.16, 2.14, -2.24, 2.28, .36), (3.28, 2.25, -2.44, 2.32, .37),
        (5.71, 2.26, -2.51, 2.36, .37), (7.68, 2.14, -2.34, 2.28, .33),
        (8.18, 2.10, -2.25, 2.24, .30),
    )), ("pink", "pink_edge", "blue", "pink") * 2, close_top=False, close_bottom=False)
    mesh.loft(profiles((
        (7.57, 2.13, -2.34, 2.28, .35), (7.78, 2.30, -2.47, 2.41, .39),
        (8.26, 2.27, -2.44, 2.39, .39), (8.43, 2.11, -2.28, 2.23, .34),
    )), ("pink", "pink_edge", "pink", "pink") * 2)
    def mitten_face(z, scale):
        return tuple((x + u * scale, 9.59 + (y - 9.59) * scale, z) for u, y in MITTEN)

    palm_face = mitten_face(-2.45, .956)
    back_face = mitten_face(2.26, .965)
    front_rim, back_rim = mitten_face(-2.18, 1), mitten_face(2.05, 1)
    mesh.ring(front_rim, palm_face, "pink_edge")
    mesh.ring(front_rim, back_rim, "pink", reverse=True)
    mesh.ring(back_rim, back_face, "pink", reverse=True)
    mesh.cap(palm_face, "pink")
    mesh.cap(back_face, "pink", reverse=True)

    def palm(u, v, relief):
        return x + u * 1.86, 9.59 - v * 1.15, -2.45 - relief

    paw_print(palm, .124, "zip_white", "sole_edge", reverse=True)
    tracks(x, ((2.70, -2.43), (3.39, -2.52), (5.71, -2.59), (7.57, -2.43)), 1.63, .18)
    cat_pull(x, 6.37, -2.70, .22)


def leg(right):
    name = "Right" if right else "Left"
    mesh.group(name + "Thigh")
    # Upper leg and boot share the same pivot and exact cross-section at their join.
    def profiles(rows):
        return [(y, -outside if right else -inside, inside if right else outside, front, back, corner)
                for y, outside, inside, front, back, corner in rows]

    front, back = ("leg_left", "leg_right") if right else ("leg_right", "leg_left")
    textures = (front, "blue", "blue", "blue", back, "navy", "navy", "navy")
    if right:
        textures = (front, "navy", "navy", "navy", back, "blue", "blue", "blue")
    join = (6.02, 2.27, 2.10, -2.35, 2.38, .32)
    thigh = profiles((
        (-.15, 2.32, 2.11, -2.44, 2.43, .36),
        (1.01, 2.40, 2.12, -2.52, 2.52, .39),
        (2.83, 2.39, 2.12, -2.48, 2.48, .36),
        (4.42, 2.31, 2.10, -2.37, 2.41, .33),
        join,
    ))
    mesh.loft(thigh, textures)

    def bind_leg_seams(profile, *, rounded_toe=False):
        for front_side in (True, False):
            for side in (-1, 1):
                def path(shift):
                    seam = []
                    for row in profile:
                        y, a, b, f, z, cut = row
                        width = b - a - 2 * cut
                        x = (a + b) / 2 + side * (width * (.5 - 5 / 23) + shift)
                        if front_side and rounded_toe:
                            y, f = toe_front(row, x)
                        seam.append((x, y, f if front_side else z))
                    return seam

                seam, blue_binding = path(0), path(.195)
                trim(blue_binding, .22, .049, "blue_edge", front=front_side, edge_material="blue")
                trim(seam, .13, .071, "pink_edge", front=front_side)

    bind_leg_seams(thigh)

    boot = profiles((
        join, (7.46, 2.35, 2.11, -2.51, 2.47, .34),
        (8.73, 2.32, 2.10, -2.43, 2.38, .31),
        (9.28, 2.28, 2.10, -2.46, 2.40, .31),
        (9.64, 2.39, 2.13, -2.72, 2.46, .38),
        (10.01, 2.53, 2.17, -3.36, 2.51, .47),
        (10.16, 2.55, 2.17, -3.66, 2.53, .50),
        (10.35, 2.57, 2.18, -4.02, 2.56, .54),
        (10.64, 2.59, 2.20, -4.42, 2.57, .45),
    ))
    centre = -.10 if right else .10
    thigh_path = [(y, f - .082) for y, _, _, f, _, _ in thigh[2:]]
    boot_path = [toe_front(row, centre) for row in boot if join[0] < row[0] < 10.10]
    zipper = thigh_path + [(y, f - .082) for y, f in boot_path] + [(10.10, -3.62)]
    joint = len(thigh_path) - 1
    # Both items use the same centreline and tooth pitch; the partition only selects which item draws each part.
    tracks(centre, zipper, 1.57, .18, skip=2, span=(0, joint))
    cat_pull(centre, 2.75, -2.69, .21)

    mesh.group(name + "Boot")
    toe_panels = (front,) * len(TOE_UVS) + textures[1:]
    mesh.loft(boot, toe_panels, close_bottom=False, outline=boot_section, columns=TOE_UVS)
    bind_leg_seams(boot, rounded_toe=True)
    mesh.loft((
        boot[-1], *profiles((
            (10.84, 2.61, 2.22, -4.51, 2.59, .47),
            (11.43, 2.61, 2.22, -4.51, 2.59, .46),
        )),
    ), ("pink",) * len(TOE_UVS) + ("pink_edge", "blue", "blue", "pink", "pink_edge", "blue", "blue"),
        close_top=False, close_bottom=False, outline=boot_section, columns=TOE_UVS)
    sole = profiles((
        (11.43, 2.61, 2.22, -4.51, 2.59, .46),
        (11.57, 2.71, 2.28, -4.62, 2.72, .48),
        (12.04, 2.71, 2.28, -4.62, 2.72, .48),
        (12.18, 2.63, 2.23, -4.52, 2.62, .43),
    ))
    mesh.loft(sole, ("sole_white",) * (len(TOE_UVS) + 7),
              close_top=False, outline=boot_section, columns=TOE_UVS)

    def outsole(u, v, relief):
        return centre + u * 1.99, 12.18 + relief, -.54 + v * 3.00

    outsole_tread(boot_section(*sole[-1]), outsole, sole[-1][0])
    paw_print(outsole, .117, "paw_pink", "paw_pink_edge")
    tracks(centre, zipper, 1.57, .18, skip=2, span=(joint, len(zipper) - 1))


def inventory_icons():
    def icon(rows, draw_extra, name):
        colors = {"b": BLUE, "l": BLUE_LIGHT, "n": NAVY, "p": PINK, "w": CREAM, "s": "#f5f5f7"}
        image = Image.new("RGBA", (16, 16))
        for y, row in enumerate(rows, 1):
            for x, cell in enumerate(row):
                if cell in colors:
                    image.putpixel((x, y), ImageColor.getcolor(colors[cell], "RGBA"))
        draw = ImageDraw.Draw(image)
        draw_extra(draw)
        image.save(ASSETS / "textures/items" / f"cat_suit_{name}.png")

    icon((
        "..pp........pp..", "..pwp......pwp..", "..pwbllllllbwp..",
        "..pbbbbbbbbbbp..", "..bwwwwwwwwwwb..", ".pwnnnnnnnnnnwp.",
        ".pwnnnnnnnnnnwp.", ".pwnnnnnnnnnnwp.", ".pwnnnnnnnnnnwp.",
        "..bwwwwwwwwwwb..", "...ppbbbbbbpp...",
    ), lambda draw: draw.line((5, 7, 7, 7), "#b8dced"), "helmet")
    icon((
        "....nnbbbnn.....", "..wwnbbbbbnww...", ".wwwnbbbbbnpww..",
        ".pppnbbbbbnppp..", ".pwpnbbbbbnpwp..", ".pp.nbbbbbn.pp..",
        "..p.nbbbbbn.p...", "....nbbbbbn.....", "....nbbbbbn.....",
        "....pbbbbbp.....", "....pbbbbbp.....", "....ppbbbpp.....",
    ), lambda draw: draw.line((7, 5, 7, 12), CREAM), "chestplate")
    icon((
        "...pbbbbbbp.....", "...pbbbbbbp.....", "...pbbbbbbp.....",
        "...pbbnbbbp.....", "...pbb.bbbp.....", "...pbb.bbbp.....",
        "...pbb.bbbp.....", "...pbb.bbbp.....", "...pbb.bbbp.....",
        "...pbb.bbbp.....", "...pbb.bbbp.....",
    ), lambda draw: draw.line((6, 4, 8, 4), THREAD), "leggings")
    icon((
        "....pbp..pbp....", "....pbp..pbp....", "....pwp..pwp....",
        "....pbp..pbp....", "....pwp..pwp....", "...ppwp.ppwp....",
        "...pbbpppbbp....", "..pppppppppp....", "...ssssssss.....",
        "...ssssssss.....",
    ), lambda draw: draw.line((4, 11, 9, 11), "#e8edf5"), "boots")


if __name__ == "__main__":
    helmet()
    torso()
    arm(right=True)
    arm(right=False)
    leg(right=True)
    leg(right=False)
    mesh.write(ASSETS / "models/cat_suit.obj")
    atlas.image.save(ASSETS / "textures/models/cat_suit.png")
    inventory_icons()
