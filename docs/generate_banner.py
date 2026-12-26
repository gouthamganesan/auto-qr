"""Rebuild docs/banner.png: python3 docs/generate_banner.py (needs Pillow).

To change the icon, replace docs/brand/app-icon.png (square). To rename the app, change NAME.
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
S = 2  # drawn at twice the size so it stays sharp on dense screens
W, H = 1280, 380
BG, INK, QUIET, LINE = '#15130C', '#f7f3e4', '#b5af9b', '#3a3729'
YELLOW = '#F5C400'
NAME = 'Auto QR'  # working name
DIVIDER, EDGE = 948, 56
ANEK = str(ROOT / 'android/app/src/main/res/font/anek_latin.ttf')
canvas = Image.new('RGB', (W * S, H * S), BG)
draw = ImageDraw.Draw(canvas)
boxes = []


def reserve(name, box):
    x0, y0, x1, y1 = box
    assert 0 <= x0 < x1 <= W and 0 <= y0 < y1 <= H, (name, box)
    for other, b in boxes:
        assert x1 <= b[0] or x0 >= b[2] or y1 <= b[1] or y0 >= b[3], (name, 'overlaps', other)
    boxes.append((name, box))


def text(name, value, xy, size, right, weight=500, width=100, color=INK):
    font = ImageFont.truetype(ANEK, size * S)
    axes = {'Weight': weight, 'Width': width}
    font.set_variation_by_axes([axes[a['name'].decode() if isinstance(a['name'], bytes) else a['name']] for a in font.get_variation_axes()])
    box = [v / S for v in draw.textbbox((xy[0] * S, xy[1] * S), value, font=font, anchor='ls')]
    assert box[2] <= right, (name, box[2], 'past', right)
    reserve(name, box)
    draw.text((xy[0] * S, xy[1] * S), value, font=font, fill=color, anchor='ls')


def paste(name, file, xy, size, radius=0):
    img = Image.open(ROOT / file).convert('RGBA')
    k = size / max(img.size)
    w, h = round(img.width * k), round(img.height * k)
    x, y = xy[0] + (size - w) // 2, xy[1] + (size - h) // 2
    reserve(name, (x, y, x + w, y + h))
    img = img.resize((w * S, h * S), Image.Resampling.LANCZOS)
    if radius:
        mask = Image.new('L', img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.width - 1, img.height - 1), radius * S, fill=255)
        img.putalpha(mask)
    canvas.paste(img, (x * S, y * S), img)
    if radius:
        draw.rounded_rectangle((x * S, y * S, (x + w) * S, (y + h) * S), radius * S, outline=LINE, width=S)


paste('Icon', 'docs/brand/app-icon.png', (EDGE, 72), 236, 58)
TEXT = 344
text('Name', NAME, (TEXT, 182), 118, DIVIDER - 26, 800, 78, YELLOW)
text('Tagline', 'Your payment QR, one tap away.', (TEXT, 236), 31, DIVIDER - 26, 600)
text('Detail', 'For auto drivers paid by UPI. No internet permission.', (TEXT, 277), 20, DIVIDER - 26, 400, color=QUIET)
reserve('Divider', (DIVIDER, 72, DIVIDER + 1, 308))
draw.rectangle((DIVIDER * S, 72 * S, (DIVIDER + 1) * S - 1, 308 * S), fill=LINE)
text('Label', 'Built with', (996, 125), 18, W - EDGE, 500, color=QUIET)
for n, (file, label) in enumerate((('android', 'Android'), ('kotlin', 'Kotlin'))):
    top = 155 + n * 66
    paste(label + ' mark', f'docs/brand/{file}.png', (996, top), 40)
    text(label, label, (1056, top + 29), 25, W - EDGE, 600)
canvas.save(ROOT / 'docs/banner.png', optimize=True)
print('Banner written; every text and image boundary checked.')
