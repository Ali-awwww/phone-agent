#!/usr/bin/env python3
"""رسومية متجر مميزة 1024×500 من هوية Agent ai الفعلية.

الهوية: أخضر مزرقّ عميق وسماوي وكهرماني من أيقونة التطبيق نفسها،
ولقطة شاشة فعلية حالية داخل إطار هاتف. نص عربي أولًا بلا ادعاءات.
يتطلب Pillow مع raqm لتشكيل العربية، وخطوط Noto Kufi/Sans Arabic.
الاستعمال: python3 store/make-feature-graphic.py [مسار لقطة الأوامر]
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
SHOT = sys.argv[1] if len(sys.argv) > 1 else os.path.expanduser(
    "~/workspace/ali-apps/phone-agent-screenshots/commands-chat-deep-night.png")

W, H = 1024, 500
img = Image.new("RGB", (W, H), (4, 47, 46))
d = ImageDraw.Draw(img, "RGBA")
for y in range(H):  # تدرج أخضر مزرقّ هادئ من هوية الأيقونة
    t = y / H
    d.line([(0, y), (W, y)], fill=(int(3 + 10 * t), int(52 - 14 * t), int(50 - 12 * t)))
for i, r in enumerate(range(90, 330, 48)):  # أقواس تردد كالأيقونة
    col = (56, 225, 255, 70) if i % 2 == 0 else (255, 176, 32, 60)
    d.arc([W - r, -r // 2, W + r, r], start=90, end=270, fill=col, width=7)

shot = Image.open(SHOT).convert("RGB")
ph = 452
pw = int(shot.width * ph / shot.height)
shot = shot.resize((pw, ph), Image.LANCZOS)
mask = Image.new("L", (pw, ph), 0)
ImageDraw.Draw(mask).rounded_rectangle([0, 0, pw, ph], 28, fill=255)
img.paste(shot, (52, 24), mask)
d.rounded_rectangle([52, 24, 52 + pw, 24 + ph], 28, outline=(56, 225, 255), width=3)

icon = Image.open(os.path.join(HERE, "icon-512.png")).convert("RGB").resize((92, 92), Image.LANCZOS)
imask = Image.new("L", (92, 92), 0)
ImageDraw.Draw(imask).rounded_rectangle([0, 0, 92, 92], 20, fill=255)
img.paste(icon, (W - 52 - 92, 40), imask)


def font(p, s):
    return ImageFont.truetype(p, s)


KUFI = "/usr/share/fonts/truetype/noto/NotoKufiArabic-Bold.ttf"
SANS = "/usr/share/fonts/truetype/noto/NotoSansArabic-Bold.ttf"
SANSR = "/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf"
LATIN = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
R = W - 52


def ar(x, y, text, f, fill, anchor="ra"):
    d.text((x, y), text, font=f, fill=fill, anchor=anchor, direction="rtl", language="ar")


d.text((R - 112, 52), "Agent ai", font=font(LATIN, 54), fill=(255, 255, 255), anchor="ra")
ar(R, 150, "وكيل هاتفك الذكي", font(KUFI, 52), (255, 209, 102))
ar(R, 228, "قل ما تريد بالعربية، فينفّذ على هاتفك", font(SANS, 31), (224, 242, 241))
ar(R, 272, "خطوة خطوة، وبموافقتك قبل الحساس", font(SANS, 31), (224, 242, 241))

x = R
for c in ["موافقة قبل الحساس", "مزوّدات مجانية بمفتاحك", "٢٦ ثيمًا كاملًا"]:
    f = font(SANS, 21)
    tw = d.textlength(c, font=f, direction="rtl", language="ar") + 34
    d.rounded_rectangle([x - tw, 340, x, 388], 24, fill=(255, 255, 255, 28),
                        outline=(56, 225, 255, 160), width=2)
    ar(x - tw / 2, 364, c, f, (255, 255, 255), anchor="mm")
    x -= tw + 14

ar(R, 438, "بياناتك على جهازك، لا حسابات ولا إعلانات", font(SANSR, 22), (168, 216, 212))
out = os.path.join(HERE, "feature-graphic-1024x500.png")
img.save(out)
print(out, img.size, os.path.getsize(out))
