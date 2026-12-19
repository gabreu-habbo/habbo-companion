"""Builds the app icon from the vector tile (icons/lajota.html, rendered by Edge into icons/lajota-tile.png and
icons/lajota-plain.png at 256 px): large sizes on the dark rounded ground, small ones the bare tile so it fills
the title bar. Writes companion.ico and the PNGs JavaFX uses for the window. Run: python make-icon.py"""
from pathlib import Path
from PIL import Image

here = Path(__file__).parent
tile = Image.open(here / "icons/lajota-tile.png").convert("RGBA")
plain = Image.open(here / "icons/lajota-plain.png").convert("RGBA")
frames = {s: (tile if s >= 64 else plain).resize((s, s), Image.LANCZOS) for s in (16, 24, 32, 48, 64, 128, 256)}
frames[256].save(here / "companion.ico", format="ICO", sizes=[(s, s) for s in frames],
                 append_images=[frames[s] for s in frames if s != 256])
res = here.parent / "src/main/resources/companion"
res.mkdir(parents=True, exist_ok=True)
for old in res.glob("icon-*.png"):
    old.unlink()
for s in (16, 24, 32, 48, 64, 256):
    frames[s].save(res / f"icon-{s}.png")
sheet = Image.new("RGBA", (256 + 48 + 32 + 16 + 40, 256), "#16171b")
x = 0
for s in (256, 48, 32, 16):
    sheet.alpha_composite(frames[s], (x, 0)); x += s + 10
sheet.save(here / "icons/icon-preview.png")
