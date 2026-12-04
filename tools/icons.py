"""Przygotowuje male ikony aplikacji z oryginalow w assets. Wymaga: pip install pillow numpy."""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

A = Path(__file__).resolve().parent.parent / "assets"
OUT = A / "app"                                          # male kopie; oryginaly w assets nietykane
OUT.mkdir(exist_ok=True)


def save(arr, name, width):
    """Przycina do widocznej czesci i zmniejsza z poprawna przezroczystoscia."""
    im = Image.fromarray(arr.clip(0, 255).astype(np.uint8), "RGBA")
    im = im.crop(im.getchannel("A").point(lambda v: 255 if v > 30 else 0).getbbox())
    size = (width, round(im.height * width / im.width))
    im.convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA").save(OUT / name, optimize=True)
    print(name, size)


gear = np.asarray(Image.open(A / "Chrome Gear Settings Icon.png").convert("RGBA")).astype(float)
gear[..., 3][gear[..., 3] < 90] = 0                      # bez bialej poswiaty wokol
yy, xx = np.mgrid[: gear.shape[0], : gear.shape[1]]
hole = np.hypot(xx - 766, yy - 511)
gear[..., 3] *= ((hole - 126) / 5).clip(0, 1)            # przezroczysty srodek
save(gear, "gear.png", 58)

# --- logo: czarne tlo -> przezroczystosc
src = np.asarray(Image.open(A / "logo.png").convert("RGB")).astype(float)
alpha = ((src.max(axis=2) - 6) / 80).clip(0, 1)
logo = np.dstack([src / np.maximum(alpha, 0.05)[..., None], alpha * 255])
save(logo, "logo.png", 360)                              # caly znak do ustawien
emblem = logo[350:668].copy()                            # same litery FS
xs = np.arange(emblem.shape[1])[None, :] + (np.arange(emblem.shape[0])[:, None] - 160) * 0.62
emblem[..., 3] *= (xs > 228) & (np.arange(emblem.shape[1])[None, :] < 1112)
emblem[..., 3] *= (src[350:668].max(axis=2) > 95)
save(emblem, "emblem.png", 120)

# ikona uruchamiania: cale logo na ciemnej plytce
S = 6
N = 96                                   # tak jak inne aplikacje App Garage; radio nie skaluje ikon
tile = Image.new("RGBA", (N * S, N * S), (0, 0, 0, 0))
shape = Image.new("L", tile.size, 0)
box = (2 * S, 2 * S, (N - 2) * S - 1, (N - 2) * S - 1)
ImageDraw.Draw(shape).rounded_rectangle(box, 15 * S, fill=255)
grad = np.zeros((N * S, N * S, 4), np.uint8)
v = np.linspace(40, 6, N * S)[:, None]
grad[..., 0], grad[..., 1], grad[..., 2], grad[..., 3] = v, v + 2, v + 6, 255
tile.paste(Image.fromarray(grad, "RGBA"), (0, 0), shape)
ImageDraw.Draw(tile).rounded_rectangle(box, 15 * S, outline=(120, 128, 140, 255), width=S)
im = Image.fromarray(logo.clip(0, 255).astype(np.uint8), "RGBA")
im = im.crop(im.getchannel("A").point(lambda q: 255 if q > 30 else 0).getbbox())
w = 84 * S
im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)
tile.alpha_composite(im, ((N * S - w) // 2, (N * S - im.height) // 2))
tile.resize((N, N), Image.LANCZOS).save(A.parent / "res/drawable-nodpi/ic_launcher.png", optimize=True)
print("ic_launcher.png", (N, N))
