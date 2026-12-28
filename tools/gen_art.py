#!/usr/bin/env python3
"""Render the plugin's icon from tools/icon.svg and draw the starter dashboard's preview. Needs librsvg and Pillow, and only when the pictures change."""
import subprocess
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
SCALE = 4  # Drawn large and shrunk, for smooth edges.
ACCENT = (3, 169, 244)
INK = (232, 234, 237)
BOX = (42, 46, 54)
CARD = (27, 30, 36)
GROUND = (17, 19, 23)


def canvas(width, height, color):
    image = Image.new('RGB', (width * SCALE, height * SCALE), color)
    return image, ImageDraw.Draw(image)


def box(draw, x, y, w, h, r, fill):
    draw.rounded_rectangle([x * SCALE, y * SCALE, (x + w) * SCALE, (y + h) * SCALE], radius=r * SCALE, fill=fill)


def circle(draw, cx, cy, r, fill):
    draw.ellipse([(cx - r) * SCALE, (cy - r) * SCALE, (cx + r) * SCALE, (cy + r) * SCALE], fill=fill)


def chevron(draw, cx, cy, size, direction, fill):
    """An arrowhead pointing up, right, down or left."""
    dx, dy = {'up': (0, -1), 'right': (1, 0), 'down': (0, 1), 'left': (-1, 0)}[direction]
    tip = (cx + dx * size, cy + dy * size)
    a = (cx - dx * size * 0.2 + dy * size, cy - dy * size * 0.2 + dx * size)
    b = (cx - dx * size * 0.2 - dy * size, cy - dy * size * 0.2 - dx * size)
    draw.line([(p[0] * SCALE, p[1] * SCALE) for p in (a, tip, b)], fill=fill, width=int(size * SCALE * 0.42), joint='curve')


def pad(draw, cx, cy, r, ring, center):
    """The navigation pad: a ring with four arrows around a center button."""
    circle(draw, cx, cy, r, ring)
    for direction, (dx, dy) in {'up': (0, -1), 'right': (1, 0), 'down': (0, 1), 'left': (-1, 0)}.items():
        chevron(draw, cx + dx * r * 0.68, cy + dy * r * 0.68, r * 0.11, direction, INK)
    circle(draw, cx, cy, r * 0.38, center)


def save(image, name, width, height):
    path = ROOT / 'assets' / name
    path.parent.mkdir(parents=True, exist_ok=True)
    image.resize((width, height), Image.LANCZOS).save(path, optimize=True)
    print(f'assets/{name}: {path.stat().st_size} bytes')


def icon():
    """The icon is drawn in tools/icon.svg. This renders it, with rsvg-convert from librsvg."""
    subprocess.run(['rsvg-convert', '-w', '256', '-h', '256', str(ROOT / 'tools/icon.svg'), '-o', str(ROOT / 'assets/icon.png')], check=True)


def preview():
    """The TV Room dashboard in outline: the remote beside lights and scenes."""
    image, draw = canvas(480, 300, GROUND)
    box(draw, 16, 16, 216, 268, 18, CARD)
    box(draw, 28, 28, 26, 26, 8, BOX)
    box(draw, 194, 28, 26, 26, 8, BOX)
    pad(draw, 124, 118, 56, BOX, ACCENT)
    for i in range(3):
        box(draw, 28 + i * 66, 188, 60, 24, 8, BOX)
    for i in range(5):
        box(draw, 28 + i * 39.6, 218, 33.6, 24, 8, BOX)
    for i in range(4):
        box(draw, 28 + i * 49.5, 248, 43.5, 28, 8, BOX)
    box(draw, 248, 22, 70, 8, 4, (90, 96, 108))
    for i in range(6):
        x, y = 248 + (i % 2) * 112, 40 + (i // 2) * 44
        box(draw, x, y, 104, 36, 12, CARD)
        circle(draw, x + 18, y + 18, 9, (255, 193, 7) if i in (0, 3) else BOX)
        box(draw, x + 34, y + 14, 52, 8, 4, (90, 96, 108))
    box(draw, 248, 180, 70, 8, 4, (90, 96, 108))
    for i in range(4):
        x, y = 248 + (i % 2) * 112, 198 + (i // 2) * 44
        box(draw, x, y, 104, 36, 12, CARD)
        circle(draw, x + 18, y + 18, 9, ACCENT if i == 1 else BOX)
        box(draw, x + 34, y + 14, 52, 8, 4, (90, 96, 108))
    save(image, 'templates/tv-room.png', 480, 300)


if __name__ == '__main__':
    icon()
    preview()
