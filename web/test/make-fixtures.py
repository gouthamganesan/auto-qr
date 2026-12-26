# Fake screenshots for testing. Run: uv run --with qrcode --with pillow --with numpy python test/make-fixtures.py
import json, pathlib, random
import qrcode
from qrcode.constants import ERROR_CORRECT_L as L, ERROR_CORRECT_M as M, ERROR_CORRECT_H as HI
from PIL import Image, ImageDraw, ImageFont, ImageFilter

OUT = pathlib.Path(__file__).resolve().parent.parent / "fixtures"
OUT.mkdir(exist_ok=True)
FONT = "/System/Library/Fonts/Helvetica.ttc"
f = lambda s: ImageFont.truetype(FONT, s)
expected = {}

PLAIN = "upi://pay?pa=test.driver@okexample&pn=Test%20Driver&aid=uGICAgIDfake0Example&cu=INR"
SIGNED = ("upi://pay?mode=02&pa=fake-merchant.0001234567@examplebank&purpose=00&mc=4121&pn=Test%20%26%20Sons%20Auto%2FCab%20Stand%2C%20T.%20Nagar"
          "&tr=FAKE0000123456789012345678901234&tn=Fare%20100%25%20digital+ok&orgid=000000&cu=INR&Tid=&url=https%3A%2F%2Fexample.com%2Fr%3Fa%3D1%26b%3D2"
          "&sign=MEUCIQDfakeFAKEfake+/0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJK/LMNOPQRSTUVWXYZ+fakeAiBnotARealSignature0000000000000000/abcdefg==")

def code(data, box, fg="#000", bg="#fff", level=M, optimize=20, border=2, dots=False):
    q = qrcode.QRCode(error_correction=level, border=border, box_size=box)
    q.add_data(data.encode("utf-8") if not data.isascii() else data, optimize=optimize)
    q.make(fit=True)
    m = q.get_matrix(); n = len(m)
    im = Image.new("RGB", (n * box * 2, n * box * 2), bg); d = ImageDraw.Draw(im)
    eye = lambda r, c: any(a <= r < a + 7 and b <= c < b + 7 for a, b in ((border, border), (border, n - border - 7), (n - border - 7, border)))
    for r in range(n):
        for c in range(n):
            if m[r][c]:
                xy = [c * box * 2, r * box * 2, (c + 1) * box * 2 - 1, (r + 1) * box * 2 - 1]
                (d.ellipse if dots and not eye(r, c) else d.rectangle)(xy, fill=fg)
    return im.resize((n * box, n * box), Image.LANCZOS)

def screen(qr, at, size=(1080, 2400), bg="#f3f5fa", ink="#222", card="#fff", soft="#dfe4ee"):
    im = Image.new("RGB", size, bg); d = ImageDraw.Draw(im); w, h = size
    d.text((50, 30), "9:41", font=f(40), fill=ink); d.rounded_rectangle([w - 120, 36, w - 50, 70], 8, outline=ink, width=4)
    d.text((60, 160), "Receive money", font=f(60), fill=ink)
    d.ellipse([w - 170, 150, w - 80, 240], fill=soft)
    x, y = at; d.rounded_rectangle([x - 50, y - 180, x + qr.width + 50, y + qr.height + 170], 40, fill=card)
    d.text((x, y - 120), "Test Driver", font=f(54), fill=ink)
    im.paste(qr, at)
    d.text((x, y + qr.height + 40), "UPI ID: test.driver@okexample", font=f(36), fill=ink)
    for i in range(2):
        d.rounded_rectangle([60 + i * (w // 2 - 30), h - 480, w // 2 - 30 + i * (w // 2 - 30), h - 360], 60, fill=soft)
        d.text((110 + i * (w // 2 - 30), h - 445), ["Download QR", "Share QR"][i], font=f(44), fill=ink)
    d.text((60, h - 260), "Scan any app to pay. Terms apply. Limits may vary by bank.", font=f(34), fill=ink)
    return im

def keep(file, im, payload=None, error=None, **more):
    im.save(OUT / file, **({"quality": 45} if file.endswith("jpg") else {}))
    expected[file] = {"payload": payload, "error": error, **more}

q = code(PLAIN, 14); keep("light.png", screen(q, (240, 700)), PLAIN, name="Test Driver", id="test.driver@okexample")
q = code(PLAIN, 14, fg="#f1f1f1", bg="#121417")
keep("dark-inverted.png", screen(q, (240, 700), bg="#0b0c0e", ink="#e8e8e8", card="#121417", soft="#2a2d33"), PLAIN, name="Test Driver", id="test.driver@okexample")
q = code(PLAIN, 12, level=HI); d = ImageDraw.Draw(q); c = q.width // 2; r = int(q.width * .115)
d.ellipse([c - r, c - r, c + r, c + r], fill="#fff"); d.ellipse([c - r + 10, c - r + 10, c + r - 10, c + r - 10], fill="#d33"); d.text((c - 28, c - 34), "Fx", font=f(56), fill="#fff")
keep("logo.png", screen(q, (240, 700)), PLAIN, name="Test Driver", id="test.driver@okexample")
q = code(SIGNED, 8, level=L); keep("merchant-signed.png", screen(q, (200, 700)), SIGNED, name="Test & Sons Auto/Cab Stand, T. Nagar", id="fake-merchant.0001234567@examplebank")
p = "upi://pay?pa=test.driver@okexample&pn=Test%20Driver&am=250.00&cu=INR"
keep("fixed-amount.png", screen(code(p, 14), (240, 700)), p, name="Test Driver", id="test.driver@okexample", amount="₹250")
keep("not-upi.png", screen(code("https://example.com/menu?table=4", 16), (240, 700)), error="That is not a UPI QR")
im = screen(Image.new("RGB", (560, 560), "#dfe4ee"), (240, 700)); keep("no-qr.png", im, error="No QR in that image")

# Harder ones
keep("small-in-tall.png", screen(code(PLAIN, 5), (880, 1900), size=(1440, 3120)), PLAIN)
q = code(PLAIN, 12, fg="#6a1fb0", level=HI, dots=True); keep("coloured-dots.png", screen(q, (200, 700)), PLAIN)
q = code(PLAIN, 14, fg="#ffd84a", bg="#ffffff"); keep("pale-yellow.png", screen(q, (240, 700)), PLAIN)
keep("whatsapp.jpg", screen(code(PLAIN, 14), (240, 700)).resize((576, 1280), Image.LANCZOS), PLAIN)
random.seed(4); bg = Image.new("RGB", (4000, 3000)); px = bg.load()
bg = Image.effect_noise((1000, 750), 60).convert("RGB").resize((4000, 3000)).filter(ImageFilter.GaussianBlur(3))
s = Image.new("RGBA", (900, 900), "#fff"); s.paste(code(PLAIN, 16, border=4).resize((900, 900)), (0, 0)); s = s.rotate(13, expand=True, resample=Image.BICUBIC)
bg.paste(s, (1500, 900), s); keep("photo-tilted.jpg", bg.filter(ImageFilter.GaussianBlur(1.5)), PLAIN)
two = screen(code(PLAIN, 11), (300, 1250)); two.paste(code("https://example.com/app", 9), (360, 420)); keep("web-and-upi.png", two, PLAIN)
p = "upi://pay?pa=test.driver@okexample&pn=டெஸ்ட் டிரைவர்&cu=INR"; keep("tamil-name.png", screen(code(p, 12), (240, 700)), p, name="டெஸ்ட் டிரைவர்")
p = "UPI://PAY?PN=%3Cimg%20src%3Dx%20onerror%3Dalert(1)%3E&PA=test.driver@okexample"; keep("hostile-name.png", screen(code(p, 12), (240, 700)), p, name="<img src=x onerror=alert(1)>")
p = "upi://pay?pa=a.really.long.test.driver.identifier.number.0000000001@okexamplebank&pn=Test%20Venkatasubramaniam%20Ramanathan%20Auto%20Driver&am=&cu=INR"
keep("long-name.png", screen(code(p, 11), (240, 700)), p, name="Test Venkatasubramaniam Ramanathan Auto Driver")
p = "upi://pay?pa=test.driver@okexample&cu=INR"; keep("no-name.png", screen(code(p, 14), (240, 700)), p, name="This QR has no name in it")
p = "upi://pay?pa=test.driver@okexample&pn=Test&pa=someone.else@okexample"; keep("two-ids.png", screen(code(p, 14), (240, 700)), error="That QR has two UPI IDs")
keep("no-id.png", screen(code("upi://pay?pn=Test%20Driver&cu=INR", 14), (240, 700)), error="That QR has no UPI ID")
(OUT / "expected.json").write_text(json.dumps(expected, indent=1, ensure_ascii=False))
print(len(expected), "fixtures")
