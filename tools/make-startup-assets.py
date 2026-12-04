"""Rebuild the startup atlas from the supplied XH trademark, using Pillow."""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("logo", type=Path)
args = parser.parse_args()
source = Image.open(args.logo).convert("RGB").crop((160, 355, 1065, 882))
cutout = Image.new("RGBA", source.size)
# The photograph has a nearly black/navy background. Remove it without
# changing the white face or gold offset, retaining antialiased edge coverage.
pixels = []
for r, g, b in source.getdata():
    alpha = max(0, min(1, (max(r, g) - 30) / 160))
    if alpha == 0:
        pixels.append((0, 0, 0, 0))
    else:
        pixels.append(tuple(round(max(0, min(255, (c - bg * (1-alpha)) / alpha)))
                            for c, bg in zip((r, g, b), (2, 15, 25))) + (round(alpha*255),))
cutout.putdata(pixels)
atlas = Image.new("RGBA", (1024, 512))
atlas.paste(cutout.resize((512, 298), Image.Resampling.LANCZOS), (0, 0))
font = ImageFont.truetype(str(ROOT / "src/main/resources/assets/meteor-client/font/google_sans_bold.ttf"), 48)
draw = ImageDraw.Draw(atlas)
advances = []
for i, c in enumerate("xiaohansense"):
    x = i * 64
    draw.text((x + 4, 366), c, font=font, fill="white", anchor="ls")
    advances.append(round(draw.textlength(c, font=font) * .75 + 1, 2))
# A reusable radial glow; its tint comes from the renderer.
glow = Image.new("RGBA", (256, 256))
glow.putdata([(255, 255, 255, round(max(0, 1 - ((x-127.5)**2+(y-127.5)**2)**.5/128)**3 * 255))
              for y in range(256) for x in range(256)])
atlas.paste(glow, (768, 0))
out = ROOT / "src/main/resources/assets/meteor-client/textures/startup/brand.png"
out.parent.mkdir(parents=True, exist_ok=True)
atlas.save(out)
print(f"Atlas: {out}\nGlyph advances: {advances}")
