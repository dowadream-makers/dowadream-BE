#!/usr/bin/env python3
"""채점용 문서 사진 만들기: testset.jsonl·drug-testset.jsonl 글자를 종이에 찍은 것처럼 그려 images/<id>.jpg로 저장.
실제 안내문 사진이 아니라 본뜬 예시다(살짝 기울임·흐림·회색 배경, 휴대폰이 보내는 것처럼 긴 변 1,600px JPEG).
  python3 make_images.py --font /path/to/korean-font.ttf
"""
import argparse, json, os, random, textwrap
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))


def render(text, font, seed):
    rnd = random.Random(seed)
    lines = []
    for raw in text.split("\n"):
        lines += textwrap.wrap(raw, 26) or [""]
    size = font.size
    w, h = 1200, max(1600, 160 + int(len(lines) * size * 1.7))
    page = Image.new("RGB", (w, h), (250, 249, 245))
    d = ImageDraw.Draw(page)
    y = 90
    for i, line in enumerate(lines):
        bold = i == 0
        d.text((80, y), line, fill=(25, 25, 25), font=font, stroke_width=1 if bold else 0, stroke_fill=(25, 25, 25))
        y += int(size * 1.7)
    # 책상 위에 놓고 찍은 것처럼: 회색 바탕, 살짝 기울임, 약한 흐림
    bg = Image.new("RGB", (w + 160, h + 160), (120, 118, 112))
    bg.paste(page, (80, 80))
    bg = bg.rotate(rnd.uniform(-1.5, 1.5), resample=Image.BICUBIC, fillcolor=(120, 118, 112))
    bg = bg.filter(ImageFilter.GaussianBlur(0.8))
    scale = 1600 / max(bg.size)
    return bg.resize((int(bg.width * scale), int(bg.height * scale)), Image.LANCZOS)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--font", required=True)
    a = ap.parse_args()
    font = ImageFont.truetype(a.font, 40)
    out = os.path.join(HERE, "images")
    os.makedirs(out, exist_ok=True)
    for name in ["testset.jsonl", "drug-testset.jsonl"]:
        for line in open(os.path.join(HERE, name), encoding="utf-8"):
            if line.strip():
                doc = json.loads(line)
                render(doc["text"], font, doc["id"]).save(os.path.join(out, doc["id"] + ".jpg"), quality=82)
                print(doc["id"])


if __name__ == "__main__":
    main()
