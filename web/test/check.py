# Reads every saved picture and print page with decoders that are not jsQR, and compares the text exactly.
# Run: uv run --with zxing-cpp --with opencv-python-headless --with pillow --with numpy --with pymupdf python test/check.py <output folder>
import json, pathlib, sys
import cv2, numpy as np, pymupdf, zxingcpp
from PIL import Image
out = pathlib.Path(sys.argv[1]) / "png"
want = json.loads((pathlib.Path(__file__).resolve().parent.parent / "fixtures/expected.json").read_text())
bad = total = 0
def say(ok, what):
    global bad, total
    total += 1
    if not ok: bad += 1; print("FAIL", what)
for file, w in want.items():
    if w["error"]: continue
    base = file.split(".")[0]; row = []
    for look in ("marigold", "peacock", "rani"):
        im = Image.open(out / f"{base}--{look}.png").convert("RGB"); a = np.array(im)
        say(im.size == (1080, 2400), f"{base} {look} size {im.size}")
        say((a[:500] == a[0, 0]).all() and (a[1976:] == a[0, 0]).all() and (a[:, :40] == a[0, 0]).all() and (a[:, -40:] == a[0, 0]).all(), f"{base} {look} clear areas")
        z = [r.text for r in zxingcpp.read_barcodes(im)]
        say(z == [w["payload"]], f"{base} {look} zxing {z}")
        small = [r.text for r in zxingcpp.read_barcodes(im.resize((540, 1200), Image.LANCZOS))]
        c = cv2.QRCodeDetector().detectAndDecode(a[:, :, ::-1].copy())[0]
        row.append(f"zxing {'ok' if z == [w['payload']] else 'NO'}, half size {'ok' if small == [w['payload']] else 'NO'}, opencv {'ok' if c == w['payload'] else 'NO'}")
        # code pixels: pure black or white only, quiet zone at least 4 modules, overall width
        r = zxingcpp.read_barcodes(im)[0].position; x0, x1, y0, y1 = r.top_left.x, r.top_right.x, r.top_left.y, r.bottom_left.y
        n = next(k for k in range(21, 178, 4) if abs(((x1 - x0) / k) - round((x1 - x0) / k)) < .06 and (a[y0 + 2, x0:x0 + round(7 * (x1 - x0) / k)] == 0).all() and (a[y0 + 2, x0 + round(7 * (x1 - x0) / k) + 2] == 255).all())
        px = round((x1 - x0) / n); quiet = a[y0 - 4 * px + 1:y1 + 4 * px - 1, x0 - 4 * px + 1:x1 + 4 * px - 1]
        core = quiet[:, :, 0]
        say(set(np.unique(core)) <= {0, 255} and (core[:4 * px - 3] == 255).all() and (core[-(4 * px - 3):] == 255).all() and (core[:, :4 * px - 3] == 255).all() and (core[:, -(4 * px - 3):] == 255).all(), f"{base} {look} quiet zone")
        say((n + 8) * px >= 720, f"{base} {look} width {(n + 8) * px}")
    doc = pymupdf.open(out / f"{base}--print.pdf"); page = doc[0]
    pix = page.get_pixmap(dpi=200); im = Image.frombytes("RGB", (pix.width, pix.height), pix.samples)
    codes = zxingcpp.read_barcodes(im)
    say(len(doc) == 1 and [c.text for c in codes] == [w["payload"]] * 6, f"{base} print pages={len(doc)} codes={len(codes)}")
    p = codes[0].position; cm = (p.top_right.x - p.top_left.x) / 200 * 2.54
    if base == "light": im.save(out.parent / "shots" / "print.png")
    print(f"{base}: {(n + 8) * px}px wide, {px}px modules, print {cm:.1f}cm | " + " | ".join(row if len(set(row)) > 1 else row[:1]))
print(f"{total - bad}/{total} checks passed")
sys.exit(bool(bad))
