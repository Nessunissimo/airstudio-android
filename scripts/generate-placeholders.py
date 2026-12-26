#!/usr/bin/env python3
"""Generate neutral placeholder assets at build time.

The upstream web build references product images, vendor logos and chime
sounds whose provenance is unclear. This unofficial Android build does not
redistribute them: every such path is replaced with an original generic
drawing (headphones / chip) or a short silent audio file, so the UI keeps
working without broken images.
"""
import pathlib
import subprocess
import sys

try:
    from PIL import Image, ImageDraw
except ImportError:  # pragma: no cover
    sys.exit("Pillow is required: pip install pillow")

WWW = pathlib.Path(sys.argv[1])
TEAL, CORAL, DARK = (45, 212, 191), (251, 113, 133), (24, 24, 32)


def headphones(size=512):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    w = max(10, size // 28)
    d.arc([size * .18, size * .14, size * .82, size * .86], 180, 360, fill=TEAL, width=w)
    for x in (.14, .74):
        d.rounded_rectangle([size * x, size * .48, size * (x + .12), size * .78],
                            radius=size * .05, fill=CORAL)
    return img


def chip(size=256):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([size * .28, size * .28, size * .72, size * .72],
                        radius=size * .06, outline=TEAL, width=max(6, size // 32))
    for i in range(4):
        p = size * (.36 + i * .09)
        for a, b in [((p, size * .28), (p, size * .14)), ((p, size * .72), (p, size * .86)),
                     ((size * .28, p), (size * .14, p)), ((size * .72, p), (size * .86, p))]:
            d.line([a, b], fill=CORAL, width=max(5, size // 40))
    return img


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


# Product / earbud images -> generic headphones drawing
for name in ["airpods-max.webp", "airpods.webp", "pro.webp"]:
    save(headphones(), WWW / "buds" / name)
svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">'
       '<path d="M20 62V50a30 30 0 0 1 60 0v12" fill="none" stroke="#2dd4bf" stroke-width="6"/>'
       '<rect x="12" y="56" width="14" height="30" rx="6" fill="#fb7185"/>'
       '<rect x="74" y="56" width="14" height="30" rx="6" fill="#fb7185"/></svg>')
for name in ["airpods-max.svg", "airpods-pro.svg", "airpods.svg"]:
    p = WWW / "buds" / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(svg)

# Vendor logos -> generic chip drawing
for name in ["bullsuper.png", "flycc.png", "starfun.png"]:
    save(chip(), WWW / "chips" / name)
p = WWW / "chips" / "bluetrum.svg"
p.parent.mkdir(parents=True, exist_ok=True)
p.write_text(svg.replace("#2dd4bf", "#a78bfa"))

# Social banner -> plain gradient-free dark card with the generic drawing
banner = Image.new("RGB", (1200, 630), DARK)
banner.paste(headphones(420), (390, 105), headphones(420))
save(banner, WWW / "og-banner.png")

# Chime sounds -> 0.15 s of silence (no third-party audio redistributed)
chime_paths = [
    "chimes/arcade/YFY_NT_Connect_or_InEar.mp3", "chimes/arcade/YFY_NT_Low_Bat.mp3",
    "chimes/arcade/YFY_NT_Noise_Anc_On.mp3", "chimes/arcade/YFY_NT_Noise_Trans.mp3",
]
for folder in ["chimes/ultra", "chimes/ultra-v170"]:
    for name in ["Doorbell.mp3", "YFY_NT_Connect_or_InEar.mp3", "YFY_NT_Disconnected.mp3",
                 "YFY_NT_Low_Bat.mp3", "YFY_NT_Noise_Adaptive.mp3", "YFY_NT_Noise_Anc_Off.mp3",
                 "YFY_NT_Noise_Anc_On.mp3", "YFY_NT_Noise_Trans.mp3", "YFY_NT_Slide_max.mp3",
                 "YFY_NT_Slide_min.mp3", "YFY_NT_Slide_normal.mp3", "YFY_NT_Slide_up.mp3"]:
        chime_paths.append(f"{folder}/{name}")
for rel in chime_paths:
    out = WWW / rel
    out.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        ["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i",
         "anullsrc=r=44100:cl=mono", "-t", "0.15", "-codec:a", "libmp3lame", str(out)],
        check=True)
print("placeholders generated in", WWW)
