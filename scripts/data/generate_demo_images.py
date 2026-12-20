"""Generate the seed product illustrations used by the demo catalog.

The generated files live under uploads/products/seed and are referenced by
migration V9. The script only needs Pillow and a Chinese font on Windows.
"""

from __future__ import annotations

import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


ROOT = Path(__file__).resolve().parents[2]
OUTPUT_DIR = ROOT / "uploads" / "products" / "seed"
FONT_REGULAR = Path(r"C:\Windows\Fonts\msyh.ttc")
FONT_BOLD = Path(r"C:\Windows\Fonts\msyhbd.ttc")

PRODUCTS = [
    (1, "旗舰手机 Pro", "星河", ("#071a3a", "#0f4c81", "#5ad1e6")),
    (2, "青春手机 Lite", "星河", ("#1c1445", "#4f37a8", "#f0a6ff")),
    (3, "无线降噪耳机", "声科", ("#062d2b", "#0c7a6b", "#b8ffdd")),
    (4, "纯棉短袖 T 恤", "简衣", ("#3b2416", "#b45f3b", "#ffe1b8")),
    (5, "印花短袖 T 恤", "简衣", ("#4a1536", "#d64573", "#ffd0de")),
    (6, "坚果大礼包", "山货铺", ("#392410", "#9a6a2f", "#ffd889")),
    (7, "辣味薯片", "脆脆", ("#451008", "#d43b21", "#ffe07a")),
]

WIDTH, HEIGHT = 900, 675


def load_font(path: Path, size: int) -> ImageFont.FreeTypeFont:
    if path.exists():
        return ImageFont.truetype(str(path), size)
    return ImageFont.load_default()


def blend(start: tuple[int, int, int], end: tuple[int, int, int], ratio: float) -> tuple[int, int, int]:
    return tuple(round(a + (b - a) * ratio) for a, b in zip(start, end))


def vertical_gradient(top: tuple[int, int, int], bottom: tuple[int, int, int]) -> Image.Image:
    image = Image.new("RGB", (WIDTH, HEIGHT))
    draw = ImageDraw.Draw(image)
    for y in range(HEIGHT):
        draw.line([(0, y), (WIDTH, y)], fill=blend(top, bottom, y / HEIGHT))
    return image


def rounded_rectangle(draw: ImageDraw.ImageDraw, box, radius, fill, outline=None, width=1):
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def wrap_text(text: str, font: ImageFont.FreeTypeFont, max_width: int) -> list[str]:
    lines: list[str] = []
    current = ""
    for character in text:
        candidate = current + character
        if draw_text_width(candidate, font) <= max_width or not current:
            current = candidate
        else:
            lines.append(current)
            current = character
    if current:
        lines.append(current)
    return lines


_MEASURE_DRAW = ImageDraw.Draw(Image.new("RGB", (1, 1)))


def draw_text_width(text: str, font: ImageFont.FreeTypeFont) -> int:
    bounds = _MEASURE_DRAW.textbbox((0, 0), text, font=font)
    return bounds[2] - bounds[0]


def create_image(product_id: int, name: str, brand: str, colors, variant: int, seed: int) -> Image.Image:
    random.seed(seed + variant)
    top, bottom, accent = colors
    base = vertical_gradient(hex_to_rgb(top), hex_to_rgb(bottom))
    overlay = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(overlay)

    # Decorative circles and card.
    for index in range(6):
        radius = random.randint(70, 190)
        cx = random.choice([random.randint(-40, 220), random.randint(WIDTH - 220, WIDTH + 40)])
        cy = random.choice([random.randint(-40, 170), random.randint(HEIGHT - 170, HEIGHT + 40)])
        draw.ellipse(
            (cx - radius, cy - radius, cx + radius, cy + radius),
            fill=hex_to_rgba(accent, 22 + index * 4),
        )

    rounded_rectangle(draw, (70, 70, WIDTH - 70, HEIGHT - 70), 42, (255, 255, 255, 20), (255, 255, 255, 55), 2)
    rounded_rectangle(draw, (86, 86, WIDTH - 86, HEIGHT - 86), 32, None, (255, 255, 255, 35), 1)

    # Bottom accent panel behind the label.
    draw.rectangle((0, HEIGHT - 92, WIDTH, HEIGHT), fill=hex_to_rgba(accent, 34))
    draw.line((0, HEIGHT - 92, WIDTH, HEIGHT - 92), fill=hex_to_rgba(accent, 150), width=2)

    brand_font = load_font(FONT_BOLD, 26)
    title_font = load_font(FONT_BOLD, 66 if len(name) <= 8 else 54)
    caption_font = load_font(FONT_REGULAR, 22)
    badge_font = load_font(FONT_BOLD, 20)

    draw.text((120, 118), brand.upper() if brand.isascii() else brand, font=brand_font, fill=(255, 255, 255, 228))
    draw.text((120, 164), "SHOPPING SYSTEM  /  DEMO", font=caption_font, fill=(255, 255, 255, 145))

    lines = wrap_text(name, title_font, WIDTH - 240)
    start_y = 235 if len(lines) == 1 else 190
    for index, line in enumerate(lines):
        shadow = draw.textbbox((0, 0), line, font=title_font)
        draw.text((122, start_y + index * 86 + 4), line, font=title_font, fill=(0, 0, 0, 80))
        draw.text((120, start_y + index * 86), line, font=title_font, fill=(255, 255, 255, 248))

    badge_text = "主图" if variant == 1 else "细节展示"
    badge_width = draw_text_width(badge_text, badge_font)
    rounded_rectangle(draw, (120, 444, 140 + badge_width, 490), 20, hex_to_rgba(accent, 180))
    draw.text((130, 452), badge_text, font=badge_font, fill=(17, 24, 39, 235))

    caption = f"NO. {product_id:02d}  ·  商品演示图片 {variant}"
    draw.text((120, HEIGHT - 62), caption, font=caption_font, fill=(255, 255, 255, 190))

    # Product number watermark.
    watermark_font = load_font(FONT_BOLD, 150)
    watermark = f"{product_id:02d}"
    bounds = draw.textbbox((0, 0), watermark, font=watermark_font)
    draw.text(
        (WIDTH - (bounds[2] - bounds[0]) - 105, HEIGHT - 270),
        watermark,
        font=watermark_font,
        fill=(255, 255, 255, 28),
    )

    return Image.alpha_composite(base.convert("RGBA"), overlay).convert("RGB")


def hex_to_rgb(value: str) -> tuple[int, int, int]:
    value = value.lstrip("#")
    return tuple(int(value[index:index + 2], 16) for index in (0, 2, 4))


def hex_to_rgba(value: str, alpha: int) -> tuple[int, int, int, int]:
    return (*hex_to_rgb(value), alpha)


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    for index, (product_id, name, brand, colors) in enumerate(PRODUCTS):
        for variant in (1, 2):
            image = create_image(product_id, name, brand, colors, variant, seed=product_id * 7)
            target = OUTPUT_DIR / f"p{product_id}-{variant}.png"
            image.save(target, "PNG", optimize=True)
            print(f"generated {target.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
