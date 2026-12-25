"""Generate the original ink-wash hero background used by the Shelf bookshelf style."""
from __future__ import annotations

import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
PREVIEW_DIR = ROOT / "tools" / "preview"
W, H = 1200, 700


def paper_gradient(top: tuple[int, int, int], bottom: tuple[int, int, int]) -> Image.Image:
    ys = np.linspace(0, 1, H)[:, None]
    arr = np.zeros((H, W, 3), dtype=np.float32)
    for c in range(3):
        arr[:, :, c] = top[c] + (bottom[c] - top[c]) * ys
    img = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    return img


def add_grain(img: Image.Image, rng: random.Random, amount: float) -> Image.Image:
    rng_np = np.random.default_rng(rng.randint(0, 2**31 - 1))
    noise = rng_np.normal(0, amount, (H, W, 1))
    arr = np.asarray(img.convert("RGB"), dtype=np.float32) + noise
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def ridge_layer(
    seed: int,
    base: float,
    amplitude: float,
    color: tuple[int, int, int, int],
    blur: float,
) -> Image.Image:
    rng = random.Random(seed)
    phase = [rng.uniform(0, math.tau) for _ in range(4)]
    freq = [rng.uniform(1.0, 2.4), rng.uniform(2.5, 4.5), rng.uniform(5.0, 8.0), rng.uniform(9.0, 14.0)]
    weights = [0.5, 0.28, 0.15, 0.07]
    pts = []
    for x in range(0, W + 8, 8):
        t = x / W
        height = sum(
            w * math.sin(t * math.pi * 2 * f + p)
            for w, f, p in zip(weights, freq, phase)
        )
        y = base + height * amplitude
        pts.append((x, y))
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw.polygon(pts + [(W, H), (0, H)], fill=color)
    return layer.filter(ImageFilter.GaussianBlur(blur))


def add_water_lines(img: Image.Image, rng: random.Random, color: tuple[int, int, int, int]) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for i in range(7):
        y = H - 150 + i * 18 + rng.uniform(-4, 4)
        x0 = rng.uniform(60, 360)
        x1 = rng.uniform(760, 1140)
        draw.line((x0, y, x1, y + rng.uniform(-3, 3)), fill=color, width=rng.choice([2, 3, 4]))
    layer = layer.filter(ImageFilter.GaussianBlur(4))
    img.alpha_composite(layer)


def make(dark: bool) -> Image.Image:
    rng = random.Random(42 if not dark else 43)
    if dark:
        base = paper_gradient((23, 20, 17), (20, 17, 14))
        ridge_colors = [
            (132, 128, 118, 80),
            (116, 113, 105, 68),
            (100, 98, 92, 56),
        ]
        sun = (190, 106, 78, 32)
        paper_rgb = (23, 20, 17)
    else:
        base = paper_gradient((245, 239, 226), (238, 228, 211))
        ridge_colors = [
            (68, 88, 97, 108),
            (78, 98, 104, 92),
            (92, 110, 113, 76),
        ]
        sun = (200, 120, 91, 48)
        paper_rgb = (245, 239, 226)

    # Soft sun / moon in the upper-right, behind the text column.
    sun_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sun_layer)
    sun_x, sun_y, sun_r = 980, 110, 80
    sd.ellipse((sun_x - sun_r, sun_y - sun_r, sun_x + sun_r, sun_y + sun_r), fill=sun)
    sun_layer = sun_layer.filter(ImageFilter.GaussianBlur(48))
    base.alpha_composite(sun_layer)

    # Three distant ridge lines, all low contrast, fading into the title area.
    base.alpha_composite(ridge_layer(11, 560, 34, ridge_colors[0], 16))
    base.alpha_composite(ridge_layer(23, 610, 42, ridge_colors[1], 22))
    base.alpha_composite(ridge_layer(37, 655, 36, ridge_colors[2], 26))

    if dark:
        water = (150, 142, 128, 26)
        haze = (21, 17, 14, 100)
        bridge_color = (150, 142, 128, 55)
    else:
        water = (107, 121, 123, 30)
        haze = (247, 240, 228, 105)
        bridge_color = (96, 112, 116, 115)

    # An arched stone bridge across the water, kept low so the title area stays quiet.
    bridge = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    bd = ImageDraw.Draw(bridge)
    bd.rectangle((615, 525, W, 590), fill=bridge_color)
    bd.ellipse((735, 535, 1080, 665), fill=(0, 0, 0, 0))
    bd.rectangle((600, 505, W, 520), fill=bridge_color)
    for x in range(630, W, 48):
        bd.rectangle((x, 505, x + 5, 530), fill=bridge_color)
    bd.line((600, 505, W, 505), fill=bridge_color, width=4)
    bridge = bridge.filter(ImageFilter.GaussianBlur(1.8))
    base.alpha_composite(bridge)

    add_water_lines(base, rng, water)

    # A quiet mist band and a light wash on the right keep hero text readable.
    overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    od.rectangle((0, 520, W, 610), fill=haze)
    overlay = overlay.filter(ImageFilter.GaussianBlur(36))
    base.alpha_composite(overlay)

    wash = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    wd = ImageDraw.Draw(wash)
    for x in range(W):
        t = max(0.0, (x - 520) / (W - 520))
        alpha = int(t * (105 if dark else 92))
        wd.line((x, 0, x, H), fill=(*base.getpixel((x, 0))[:3], alpha))
    base.alpha_composite(wash)

    # Fade the top and bottom edges into the page paper so the hero blends in.
    fade = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    fade_np = np.zeros((H, W, 4), dtype=np.uint8)
    top_len = 65
    bottom_len = 100
    for y in range(H):
        if y < top_len:
            a = int(255 * (1 - y / top_len))
        elif y > H - bottom_len:
            a = int(255 * ((y - (H - bottom_len)) / bottom_len))
        else:
            a = 0
        if a:
            fade_np[y, :, :3] = paper_rgb
            fade_np[y, :, 3] = a
    fade = Image.fromarray(fade_np, "RGBA")
    base.alpha_composite(fade)

    base = add_grain(base, rng, 3.0 if dark else 2.2)
    return base.convert("RGB")


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    for dark, suffix in ((False, "light"), (True, "dark")):
        img = make(dark)
        img.save(OUT_DIR / f"bg_shelf_ink_{suffix}.webp", "WEBP", quality=90, method=6)
        img.save(PREVIEW_DIR / f"bg_shelf_ink_{suffix}.png", "PNG", optimize=True)
        print(f"wrote {suffix}: {img.size}")


if __name__ == "__main__":
    main()
