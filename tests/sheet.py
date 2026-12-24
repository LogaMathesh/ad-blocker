"""Contact sheet of saved cards. Usage: sheet.py DIR OUT.png CARD..."""
import sys
from PIL import Image, ImageDraw
d, out, cards = sys.argv[1], sys.argv[2], sys.argv[3:]
w, h, cols = 330, 715, 5
rows = -(-len(cards) // cols)
sheet = Image.new("RGB", (w * cols, (h + 24) * rows), "white")
for i, c in enumerate(cards):
    im = Image.open(f"{d}/{c}.png").convert("RGB").resize((w - 8, h))
    x, y = i % cols * w, i // cols * (h + 24)
    sheet.paste(im, (x, y + 24)); ImageDraw.Draw(sheet).text((x + 4, y + 6), "card " + c, fill="black")
sheet.save(out)
