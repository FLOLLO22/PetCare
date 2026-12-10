"""Genera los íconos PNG de la PWA (ejecutar una vez: python3 scripts/make-icons.py)."""
from PIL import Image, ImageDraw
import os

OUT = os.path.join(os.path.dirname(__file__), '..', 'public', 'icons')
BG, FG = (13, 148, 136), (255, 255, 255)


def paw(size, padding_ratio):
    img = Image.new('RGBA', (size, size), BG + (255,))
    d = ImageDraw.Draw(img)
    pad = size * padding_ratio
    s = size - 2 * pad
    cx = size / 2
    # almohadilla principal
    d.ellipse([cx - s * 0.24, pad + s * 0.45, cx + s * 0.24, pad + s * 0.85], fill=FG)
    # dedos
    for dx, dy in [(-0.30, 0.30), (-0.11, 0.14), (0.11, 0.14), (0.30, 0.30)]:
        x, y, r = cx + dx * s, pad + dy * s + s * 0.08, s * 0.095
        d.ellipse([x - r, y - r * 1.2, x + r, y + r * 1.2], fill=FG)
    return img


def rounded(img, radius_ratio):
    mask = Image.new('L', img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.size[0], img.size[1]], radius=int(img.size[0] * radius_ratio), fill=255)
    out = Image.new('RGBA', img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


os.makedirs(OUT, exist_ok=True)
rounded(paw(192, 0.12), 0.22).save(os.path.join(OUT, 'icon-192.png'))
rounded(paw(512, 0.12), 0.22).save(os.path.join(OUT, 'icon-512.png'))
paw(512, 0.22).save(os.path.join(OUT, 'maskable-512.png'))  # zona segura para íconos adaptables
paw(180, 0.14).convert('RGB').save(os.path.join(OUT, 'apple-touch-icon.png'))
mono = Image.new('RGBA', (96, 96), (0, 0, 0, 0))
p = paw(96, 0.1)
mono.paste((255, 255, 255, 255), (0, 0), Image.eval(p.split()[0], lambda v: 255 if v > 200 else 0))
mono.save(os.path.join(OUT, 'badge-96.png'))
print('íconos generados')
