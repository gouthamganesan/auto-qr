"""Builds every copy of the app icon from one picture of the auto.

uv run --with pillow --with numpy --with scipy python art/icon/build.py [auto-on-green.webp]
With a picture, it first cuts the auto off its green background into art/icon/auto.png.
"""
import pathlib, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / 'android/app/src/main/res'
AUTO = ROOT / 'art/icon/auto.png'
MIDDLE, EDGE = (42, 157, 148), (6, 74, 74)  # teal, the same as drawable/ic_launcher_background.xml
WINDOW = (152, 104, 872, 824)               # the part of the 1024 picture a launcher shows

def cut_out(path):
    from scipy import ndimage
    a = np.asarray(Image.open(path).convert('RGB').resize((1024, 1024))).astype(float)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    green = g - np.maximum(r, b)
    alpha = np.clip(1 - (green - 12) / 150, 0, 1)
    parts, _ = ndimage.label(alpha > 0.5)                                   # keep the auto, drop stray marks
    auto = parts == np.bincount(parts[parts > 0]).argmax()
    alpha *= ndimage.binary_dilation(auto, iterations=2)
    alpha = np.clip((ndimage.gaussian_filter(alpha, 0.6) - 0.35) / 0.6, 0, 1)  # pull the edge in past the green
    g = np.minimum(g, np.maximum(r, b))
    Image.fromarray(np.dstack([r, g, b, alpha * 255]).clip(0, 255).astype('uint8'), 'RGBA').save(AUTO, optimize=True)

def layer(size, dp):
    """The auto with its shadow on a clear square, dp units wide. Launchers show the middle 72."""
    k = size / dp * 72 / (WINDOW[2] - WINDOW[0])
    auto = Image.open(AUTO).resize((round(1024 * k),) * 2, Image.LANCZOS)
    x = round(size / 2 - (WINDOW[0] + WINDOW[2]) / 2 * k)
    y = round(size / 2 - (WINDOW[1] + WINDOW[3]) / 2 * k)
    out = Image.new('RGBA', (size, size))
    for down, blur, dark in ((10, 9, 0.35), (26, 30, 0.40)):
        m = Image.new('L', (size, size))
        m.paste(auto.getchannel('A').point(lambda v: int(v * dark)), (x, y + round(down * k)))
        out = Image.alpha_composite(out, Image.merge('RGBA', [Image.new('L', (size, size), c) for c in (0, 22, 22)] + [m.filter(ImageFilter.GaussianBlur(blur * k))]))
    top = Image.new('RGBA', (size, size)); top.paste(auto, (x, y))
    return Image.alpha_composite(out, top)

def finished(size, round_=False, shape=True):
    s = size * 2
    y, x = np.mgrid[0:s, 0:s] / s
    t = np.clip(np.hypot(x - 0.5, y - 0.3) / 0.8, 0, 1)[..., None]
    im = Image.fromarray((np.array(MIDDLE) * (1 - t) + np.array(EDGE) * t).astype('uint8'), 'RGB').convert('RGBA')
    im = Image.alpha_composite(im, layer(s, 72))
    if shape:
        m = Image.new('L', (s, s)); d = ImageDraw.Draw(m)
        d.ellipse([0, 0, s - 1, s - 1], fill=255) if round_ else d.rounded_rectangle([0, 0, s - 1, s - 1], s * 0.24, fill=255)
        im.putalpha(m)
    return im.resize((size, size), Image.LANCZOS)

if __name__ == '__main__':
    if len(sys.argv) > 1: cut_out(sys.argv[1])
    (RES / 'drawable-nodpi').mkdir(exist_ok=True)
    layer(648, 108).save(RES / 'drawable-nodpi/ic_launcher_auto.webp', quality=90, method=6)
    finished(512, shape=False).save(ROOT / 'docs/brand/app-icon.png', optimize=True)
