"""Generate the original backpack textures. Run with Python 3 and Pillow."""

from math import pi, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw


TEXTURES = (
    Path(__file__).resolve().parents[1]
    / "src/main/resources/assets/elinarcurios/textures"
)
FRAME_SIZE = 24
FRAME_COUNT = 64
WHITE = "#fff4e8"
BLUE = "#9bd9fd"
PINK = "#ff92bc"
DARK = "#222049"

INFINITY = (
    ".###....###.",
    "##.##..##.##",
    "#...####...#",
    "##.##..##.##",
    ".###....###.",
)


def draw_infinity(draw, x, y, pattern, color):
    for row, line in enumerate(pattern):
        for column, pixel in enumerate(line):
            if pixel == "#":
                draw.point((x + column, y + row), fill=color)


def shell_texture():
    image = Image.new("RGBA", (64, 64))
    draw = ImageDraw.Draw(image)

    def face(x, y, width, height, color):
        draw.rectangle((x, y, x + width - 1, y + height - 1), fill=color)

    def box(u, v, width, height, depth, light, front, shade, edge):
        """Fill the six faces in Minecraft ModelBox's unfolded UV layout."""
        corners = {
            "top": (u + depth, v, width, depth, light),
            "bottom": (u + depth + width, v, width, depth, shade),
            "left": (u, v + depth, depth, height, edge),
            "inner": (u + depth, v + depth, width, height, shade),
            "right": (u + depth + width, v + depth, depth, height, edge),
            "outer": (u + depth * 2 + width, v + depth, width, height, front),
        }
        for rectangle in corners.values():
            face(*rectangle)
        return corners["outer"][:2]

    box(0, 0, 7, 9, 3, "#fffaf4", WHITE, "#c7c0c8", "#e6dce0")
    box(0, 13, 8, 7, 2, "#b3e2fd", BLUE, "#5e91bb", "#7eb8df")
    x, y = box(22, 0, 6, 6, 1, "#b8e5fb", BLUE, "#49678f", "#658eb7")
    face(x + 1, y + 1, 4, 4, DARK)
    draw.point((x + 5, y), fill="#e4f7ff")
    draw.point((x, y + 5), fill="#e4f7ff")

    x, y = box(22, 9, 2, 2, 2, "#c9edff", "#fff6eb", "#5e91bb", "#8cc9ee")
    draw.point((x, y), fill="#ffd0df")
    draw.point((x + 1, y), fill=PINK)
    draw.point((x, y + 1), fill=PINK)
    draw.point((x + 1, y + 1), fill="#d9659d")
    box(32, 9, 1, 1, 6, "#a9dffa", BLUE, "#547ea8", "#73afd8")
    box(32, 18, 1, 7, 1, "#a9dffa", BLUE, "#547ea8", "#73afd8")
    box(22, 16, 1, 2, 1, "#a9dffa", BLUE, "#547ea8", "#73afd8")
    box(22, 23, 1, 2, 2, "#ffc2d7", PINK, "#c96093", "#ef80ad")
    box(32, 28, 1, 1, 1, "#ffc2d7", PINK, "#c96093", "#ef80ad")
    face(0, 40, 14, 6, WHITE)
    draw_infinity(draw, 1, 41, INFINITY, "#d85596")
    return image


def window_atlas():
    atlas = Image.new("RGBA", (256, 256))
    rng = Random(42)
    dust = [
        (rng.randrange(3, 21), rng.randrange(3, 21), rng.randrange(4), rng.random() * 2 * pi)
        for _ in range(40)
    ]
    glints = [(17, 5, 0.9), (6, 17, 3.0), (18, 18, 5.0)]
    shades = ("#15122d", "#1d163a", "#241a49", "#2d1e58", "#392465", "#492d77", "#613a8d")
    edge = FRAME_SIZE - 1

    for frame in range(FRAME_COUNT):
        image = Image.new("RGBA", (FRAME_SIZE, FRAME_SIZE))
        draw = ImageDraw.Draw(image)
        phase = 2 * pi * frame / FRAME_COUNT
        for y in range(FRAME_SIZE):
            for x in range(FRAME_SIZE):
                corner = min(x + y, x + edge - y, edge - x + y, 2 * edge - x - y)
                if corner < 3:
                    draw.point((x, y), fill="#222049")
                    continue

                warp = 0.60 * sin(0.26 * x + phase) + 0.34 * sin(0.33 * y - phase)
                ribbon = 0.5 + 0.5 * sin((x + 1.3 * y) * 0.42 + warp - phase)
                intensity = (ribbon ** 4) * (0.75 + 0.25 * sin(0.2 * x - 0.28 * y + phase))
                shade = min(len(shades) - 1, 1 + int(intensity * 5.8))
                if corner == 3 or min(x, y, edge - x, edge - y) == 0:
                    shade = max(0, shade - 2)
                draw.point((x, y), fill=shades[shade])

        for x, y, size, offset in dust:
            brightness = sin(phase * (1 + size % 2) + offset)
            if brightness > 0.72:
                draw.point((x, y), fill=("#7253a2", "#9d6ec1", "#be8bdd", "#d598d2")[size])

        for x, y, offset in glints:
            brightness = sin(phase + offset)
            draw.point((x, y), fill="#ffeac0" if brightness > -0.05 else "#9e7caa")
            if brightness > 0.30:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    draw.point((x + dx, y + dy), fill="#f4c39e" if brightness > 0.82 else "#8b638f")

        draw.line((3, 6, 7, 2), fill="#939bc6")
        draw.line((3, 7, 8, 2), fill="#625f93")
        draw.line((6, 6, 9, 3), fill="#5a5687")
        atlas.paste(image, (frame % 8 * FRAME_SIZE, frame // 8 * FRAME_SIZE))
    return atlas


def item_icon():
    icon = Image.new("RGBA", (16, 16))
    draw = ImageDraw.Draw(icon)
    draw.polygon(
        [(4, 1), (6, 1), (6, 3), (9, 3), (9, 1), (11, 1), (11, 3),
         (12, 3), (12, 5), (13, 5), (13, 12), (12, 12), (12, 14),
         (3, 14), (3, 12), (2, 12), (2, 5), (3, 5), (3, 3), (4, 3)],
        fill="#436586",
    )
    draw.rectangle((4, 4, 11, 12), fill=WHITE)
    draw.rectangle((3, 6, 12, 10), fill=BLUE)
    draw.rectangle((5, 5, 10, 10), fill=DARK)
    draw.rectangle((6, 6, 9, 9), fill="#42286a")
    draw.line((6, 9, 9, 7), fill="#68428c")
    draw.point((8, 6), fill="#ffe8b3")
    draw.point((6, 9), fill="#cda7eb")
    for x in (5, 10):
        draw.point((x, 2), fill=PINK)
        draw.point((x, 12), fill=PINK)
    draw.line((6, 11, 9, 11), fill=PINK)
    draw.line((4, 13, 11, 13), fill="#76acd6")
    return icon


if __name__ == "__main__":
    shell_texture().save(TEXTURES / "models/spacetimeBackpack.png")
    window_atlas().save(TEXTURES / "models/spacetimeBackpackWindow.png")
    item_icon().save(TEXTURES / "items/infiniteBackpack.png")
