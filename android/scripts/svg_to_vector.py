"""Turns a plain SVG (path, rect, circle, ellipse; no transforms) into an Android vector drawable.

usage: svg_to_vector.py in.svg out.xml width_dp
"""
import sys, re
import xml.etree.ElementTree as ET
from xml.sax.saxutils import quoteattr

src, out, width = sys.argv[1], sys.argv[2], float(sys.argv[3])
root = ET.parse(src).getroot()
x0, y0, w, h = map(float, re.split(r"[ ,]+", root.get("viewBox").strip()))
assert (x0, y0) == (0, 0), "viewBox must start at 0 0"
KEYS = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-rule", "opacity", "fill-opacity")
f = lambda v: f"{v:.2f}".rstrip("0").rstrip(".")
lines = []

def oval(cx, cy, rx, ry):
    return f"M{f(cx-rx)},{f(cy)}a{f(rx)},{f(ry)} 0 1,0 {f(2*rx)},0a{f(rx)},{f(ry)} 0 1,0 {f(-2*rx)},0z"

def data(tag, e):
    n = lambda k, d=0.0: float(e.get(k, d))
    if tag == "path": return e.get("d")
    if tag == "circle": return oval(n("cx"), n("cy"), n("r"), n("r"))
    if tag == "ellipse": return oval(n("cx"), n("cy"), n("rx"), n("ry"))
    if tag == "rect":
        x, y, W, H = n("x"), n("y"), n("width"), n("height")
        r = min(float(e.get("rx", e.get("ry", 0))), W / 2, H / 2)
        if not r: return f"M{f(x)},{f(y)}h{f(W)}v{f(H)}h{f(-W)}z"
        a = f"a{f(r)},{f(r)} 0 0,1 "
        return (f"M{f(x+r)},{f(y)}h{f(W-2*r)}{a}{f(r)},{f(r)}v{f(H-2*r)}{a}{f(-r)},{f(r)}"
                f"h{f(2*r-W)}{a}{f(-r)},{f(-r)}v{f(2*r-H)}{a}{f(r)},{f(-r)}z")
    raise SystemExit(f"unsupported element <{tag}>")

def walk(e, inherited):
    tag = e.tag.split("}")[-1]
    if tag in ("title", "desc", "metadata", "defs"): return
    assert not e.get("transform") and not e.get("style"), f"<{tag}> uses transform or style"
    s = {**inherited, **{k: e.get(k) for k in KEYS if e.get(k) is not None}}
    if tag in ("svg", "g"):
        for c in e: walk(c, s)
        return
    a = [f"android:pathData={quoteattr(re.sub(chr(10), ' ', data(tag, e)))}"]
    alpha = float(s.get("opacity", 1)) * float(s.get("fill-opacity", 1))
    if s.get("fill", "#000000") != "none":
        a.append(f'android:fillColor="{s.get("fill", "#000000")}"')
        if alpha < 1: a.append(f'android:fillAlpha="{f(alpha)}"')
        if s.get("fill-rule") == "evenodd": a.append('android:fillType="evenOdd"')
    if s.get("stroke", "none") != "none":
        a += [f'android:strokeColor="{s["stroke"]}"', f'android:strokeWidth="{s.get("stroke-width", "1")}"']
        if s.get("stroke-linecap"): a.append(f'android:strokeLineCap="{s["stroke-linecap"]}"')
        if s.get("stroke-linejoin"): a.append(f'android:strokeLineJoin="{s["stroke-linejoin"]}"')
    lines.append("    <path " + " ".join(a) + " />")

walk(root, {})
open(out, "w").write(
    f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{f(width)}dp" android:height="{f(width*h/w)}dp"'
    f' android:viewportWidth="{f(w)}" android:viewportHeight="{f(h)}">\n' + "\n".join(lines) + "\n</vector>\n")
print(out, len(lines), "shapes")
