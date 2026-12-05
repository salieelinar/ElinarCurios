"""Bake the three backpack GUI shells. All coordinates are Minecraft GUI units."""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
TEXTURES = ROOT / "src/main/resources/assets/elinarcurios/textures"
OUT = TEXTURES / "gui/backpack"
S = 2


def plate(draw, x, y, w, h, cut, fill):
    x, y, w, h, c = (int(v*S) for v in (x,y,w,h,cut))
    r, b = x+w-1, y+h-1
    draw.polygon([(x+c,y),(r-c,y),(r,y+c),(r,b-c),(r-c,b),(x+c,b),(x,b-c),(x,y+c)], fill)


def shell(w,h):
    im = Image.new("RGBA",(w*S,h*S))
    d = ImageDraw.Draw(im)
    for inset, bottom, color in ((0,0,"#26394a"),(1,2,"#799cb6"),(3,4,"#475d71"),(4,5,"#324354")):
        plate(d,inset,inset,w-2*inset,h-inset-bottom, max(1,6-inset),color)
    return im,d


def grid(d,x,y,cols,rows):
    plate(d,x-1,y-1,18*cols+2,18*rows+2,1,"#495c6d")
    for row in range(rows):
        for col in range(cols):
            a,b=x+18*col,y+18*row
            plate(d,a,b,18,18,0,"#4d6071")
            plate(d,a+1,b+1,17,17,0,"#728395")
            plate(d,a+1,b+1,16,16,0,"#657485")


def emblem(im,d,x,y,w,h):
    plate(d,x,y,w,h,2,"#799cb6")
    art=Image.open(TEXTURES/"models/spacetimeBackpackWindow.png").crop((0,0,96,96))
    im.paste(art.resize(((w-4)*S,(h-4)*S)),((x+2)*S,(y+2)*S))
    rows=[".###...###.","##.##.##.##","#...###...#","##.##.##.##",".###...###."]
    for j,row in enumerate(rows):
        for i,bit in enumerate(row):
            if bit=="#":
                plate(d,x+(w-11)/2+i,y+(h-5)/2+j,1,1,0,"#e3a8c6")


def pack(im,x,y,h):
    art=Image.open(ROOT/"tools/backpack-front.png").convert("RGBA")
    mask=Image.new("L",art.size)
    p=[(30,2),(97,2),(97,26),(192,26),(192,2),(258,2),(258,40),(264,40),(264,58),(282,58),
       (282,168),(286,168),(286,209),(282,209),(282,309),(264,309),(264,333),(244,333),(244,356),
       (44,356),(44,333),(24,333),(24,310),(5,310),(5,209),(1,209),(1,168),(5,168),(5,59),
       (24,59),(24,38),(30,38)]
    ImageDraw.Draw(mask).polygon(p,255)
    art.putalpha(mask)
    art.thumbnail((h*S,h*S),Image.Resampling.LANCZOS)
    im.alpha_composite(art,(x*S,y*S))


def latches(d,w,h):
    for x in (37,w-48):
        plate(d,x,h-6,11,4,1,"#bf8da7")
        plate(d,x+3,h-5,5,2,0,"#50687e")


def main():
    OUT.mkdir(exist_ok=True)
    im,d=shell(500,304)
    emblem(im,d,10,6,25,14)
    plate(d,9,23,482,1,0,"#6e879a")
    grid(d,7,43,27,9)
    plate(d,9,208,482,1,0,"#6e879a")
    grid(d,169,219,9,3)
    grid(d,169,277,9,1)
    pack(im,13,228,53)
    plate(d,349,218,1,75,0,"#5f7689")
    latches(d,500,304)
    im.save(OUT/"inventory.png")

    im,d=shell(420,236)
    emblem(im,d,11,7,24,14)
    plate(d,11,25,398,1,0,"#6e879a")
    plate(d,11,31,93,191,3,"#50667a")
    plate(d,12,32,91,189,2,"#394d5f")
    plate(d,18,117,78,1,0,"#5b7286")
    pack(im,37,134,51)
    latches(d,420,236)
    im.save(OUT/"settings.png")

    im,d=shell(500,186)
    for x in (6,8):
        for y in (6,8,10): plate(d,x,y,1,1,0,"#88a1b5")
    emblem(im,d,12,3,20,12)
    grid(d,7,17,27,9)
    im.save(OUT/"overlay.png")

    im=Image.new("RGBA",(32*S,96*S))
    d=ImageDraw.Draw(im)
    # Faces stay dark enough for pearl lettering. Pink edges identify the active states.
    button_colors = (
        ("#425a70", "#647d92", "#8097a9"),  # tab / category
        ("#455f74", "#6d879c", "#859dad"),  # step / inactive switch
        ("#905f76", "#bf8da7", "#d4a6be"),  # active
        ("#526e87", "#819eb5", "#a0b5c4"),  # hover
        ("#93657d", "#d2a0b9", "#dfb5ca"),  # active hover
        ("#4c677f", "#7495ad", "#95adbf"),  # action
    )
    for i, (bg, edge, highlight) in enumerate(button_colors):
        y=i*16
        plate(d,0,y+1,32,15,2,edge)
        plate(d,0,y,32,15,2,edge)
        plate(d,1,y+1,30,12,1,bg)
        plate(d,3,y+1,26,.5,0,highlight)
    im.save(OUT/"buttons.png")

    # Small movement, health and effect symbols used by the category tabs.
    icons = (
        (".#..#...", "..#..#..", "...#..#.", "....#..#", "...#..#.", "..#..#..", ".#..#...", "........"),
        ("........", ".##..##.", "########", "########", ".######.", "..####..", "...##...", "........"),
        ("..##....", "########", "..##....", "........", ".....##.", "########", ".....##.", "........"),
    )
    im = Image.new("RGBA", (24*S, 8*S))
    d = ImageDraw.Draw(im)
    for i, icon in enumerate(icons):
        for y, row in enumerate(icon):
            for x, pixel in enumerate(row):
                if pixel == "#":
                    plate(d, i*8+x, y, 1, 1, 0, "#ffffff")
    im.save(OUT/"categories.png")

if __name__=="__main__":
    main()
