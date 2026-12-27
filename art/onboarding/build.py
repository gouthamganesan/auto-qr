"""Turns the two toy pictures into the onboarding art.

uv run --with pillow --with numpy --with scipy --with segno python art/onboarding/build.py

Both are cut off their green background with the same crop, so the auto stays still when you swipe.
The phone in the second one gets a real QR that only says "My QR"; image models can't draw one that scans.
"""
import pathlib
import numpy as np, segno
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage
HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parents[1] / 'android/app/src/main/res/drawable-nodpi'
CROP, SCALE = (48, 140, 816, 1084), 1.5
WHEELS = (0.107, 0.50, 0.892)  # the middle of each tyre, as a part of the width

def cut_out(path):
    a = np.asarray(Image.open(path).convert('RGB')).astype(float)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    alpha = np.clip(1 - (g - np.maximum(r, b) - 12) / 150, 0, 1)
    parts, _ = ndimage.label(alpha > 0.5)
    big = np.isin(parts, [i for i, n in enumerate(np.bincount(parts.ravel())) if i and n > 1500])  # the auto and any loose cards
    alpha *= ndimage.binary_dilation(big, iterations=2)
    alpha = np.clip((ndimage.gaussian_filter(alpha, 0.6) - 0.35) / 0.6, 0, 1)                     # pull the edge in past the green
    g = np.minimum(g, np.maximum(r, b))
    # Green light through the back window leaves an olive rim on his ears, so take more out around that hole.
    clear, _ = ndimage.label(alpha < 0.5)
    rim = ndimage.binary_dilation((clear > 0) & (clear != clear[0, 0]), iterations=6)
    g = np.where(rim, np.minimum(g, 0.58 * r + 0.42 * b), g)
    return a, Image.fromarray(np.dstack([r, g, b, alpha * 255]).clip(0, 255).astype('uint8'), 'RGBA')

def enlarge(im):
    im = im.crop(CROP)
    return im.resize((round(im.width * SCALE), round(im.height * SCALE)), Image.LANCZOS)

def blank_screen(a):
    """The biggest pure white patch is the phone's screen."""
    parts, _ = ndimage.label(a.min(-1) > 246)
    ys, xs = np.where(parts == np.bincount(parts[parts > 0]).argmax())
    return [(v - o) * SCALE for v, o in ((xs.min(), CROP[0]), (ys.min(), CROP[1]), (xs.max() + 1, CROP[0]), (ys.max() + 1, CROP[1]))]

def add_code(im, box):
    code = [list(row) for row in segno.make('My QR', error='m', micro=False).matrix]
    n = len(code); cell = int((box[2] - box[0]) * 0.80 // n)
    x0, y0 = round((box[0] + box[2] - n * cell) / 2), round((box[1] + box[3] - n * cell) / 2)
    d = ImageDraw.Draw(im)
    for y, row in enumerate(code):
        for x, on in enumerate(row):
            if on: d.rectangle([x0 + x * cell, y0 + y * cell, x0 + (x + 1) * cell - 1, y0 + (y + 1) * cell - 1], fill=(12, 12, 12, 255))
    print('screen', [round(v) for v in box], 'modules', n, 'of', cell, 'px')

def with_ground(im):
    """Stands the auto on the floor: one soft shadow under all of it, darkest where the tyres touch."""
    w, h = im.size
    taller = Image.new('RGBA', (w, round(h * 1.03)))  # room for the shadow to fade out
    taller.paste(im, (0, 0)); im = taller
    alpha = np.asarray(im.getchannel('A')) > 128
    floor = [np.where(alpha[:, int(x * w)])[0].max() for x in WHEELS]
    back, front = min(floor[0], floor[2]), floor[1]
    out = Image.new('RGBA', im.size)
    def shade(draw, dark, blur):
        nonlocal out
        m = Image.new('L', im.size); draw(ImageDraw.Draw(m))
        m = m.filter(ImageFilter.GaussianBlur(w * blur)).point(lambda v: int(v * dark))
        out = Image.alpha_composite(out, Image.merge('RGBA', [Image.new('L', im.size, c) for c in (0, 18, 18)] + [m]))
    def under_tyres(half, tall):
        def draw(d):
            for x, y in zip(WHEELS, floor):
                d.ellipse([(x - half) * w, y - tall * 1.3 * h, (x + half) * w, y + tall * h], fill=255)
        return draw
    shade(lambda d: d.polygon([(0.09 * w, back - 0.035 * h), (0.91 * w, back - 0.035 * h), (0.90 * w, back + 0.004 * h),
                               (0.60 * w, front), (0.40 * w, front), (0.10 * w, back + 0.004 * h)], fill=255), 0.50, 0.022)
    shade(under_tyres(0.075, 0.012), 0.55, 0.012)
    shade(under_tyres(0.045, 0.006), 0.75, 0.004)
    return Image.alpha_composite(out, im)

for source, name in (('toy-1-searching.jpg', 'art_searching'), ('toy-2-found.jpg', 'art_driver')):
    raw, picture = cut_out(HERE / source)
    picture = enlarge(picture)
    if name == 'art_driver': add_code(picture, blank_screen(raw))
    picture = with_ground(picture)
    picture.save(OUT / f'{name}.webp', quality=88, method=6)
    print(name, picture.size, (OUT / f'{name}.webp').stat().st_size // 1024, 'KB')
