"""Generate the original backpack textures. Run with Python 3, Pillow and NumPy."""

from math import pi
from pathlib import Path

import numpy as np

from PIL import Image, ImageDraw

from backpack_mesh import write_model


TEXTURES = (
    Path(__file__).resolve().parents[1]
    / "src/main/resources/assets/elinarcurios/textures"
)
FRAME_SIZE = 96
FRAME_COUNT = 64
WHITE = "#fff4e8"
BLUE = "#9bd9fd"
PINK = "#ff92bc"
DARK = "#222049"

def window_atlas():
    # Use the approved front view as the first frame. Warp the liquid in a
    # periodic field while anchoring the glass reflection and the three glints.
    reference = Image.open(Path(__file__).with_name("backpack-front.png"))
    still = reference.crop((69,105,218,239)).resize((FRAME_SIZE,FRAME_SIZE),Image.Resampling.LANCZOS)
    pixels = np.asarray(still, dtype=float)
    y,x = np.mgrid[:FRAME_SIZE,:FRAME_SIZE]
    edge = np.minimum.reduce((x, y, FRAME_SIZE-1-x, FRAME_SIZE-1-y))
    weight = np.clip(edge/7,0,1) * np.clip((x+y-26)/10,0,1)
    for sx,sy in ((74,17),(18,71),(80,63)):
        weight *= np.clip((np.hypot(x-sx,y-sy)-4)/6,0,1)
    atlas = Image.new("RGB",(1024,1024))
    for frame in range(FRAME_COUNT):
        phase = 2*pi*frame/FRAME_COUNT
        dx = (np.sin(y*.045+phase)-np.sin(y*.045))*4.5
        dy = (np.cos(x*.048+phase)-np.cos(x*.048))*3.0
        u,v = np.clip(x+dx*weight,0,FRAME_SIZE-1),np.clip(y+dy*weight,0,FRAME_SIZE-1)
        a,b = u.astype(int),v.astype(int)
        next_a,next_b = np.minimum(a+1,FRAME_SIZE-1),np.minimum(b+1,FRAME_SIZE-1)
        fu,fv = (u-a)[:,:,None],(v-b)[:,:,None]
        rgb = (1-fv)*((1-fu)*pixels[b,a]+fu*pixels[b,next_a])
        rgb += fv*((1-fu)*pixels[next_b,a]+fu*pixels[next_b,next_a])
        atlas.paste(Image.fromarray(rgb.round().astype("uint8")),(frame%8*FRAME_SIZE,frame//8*FRAME_SIZE))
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
    write_model(TEXTURES).save(TEXTURES / "models/spacetimeBackpack.png")
    window_atlas().save(TEXTURES / "models/spacetimeBackpackWindow.png")
    item_icon().save(TEXTURES / "items/infiniteBackpack.png")
