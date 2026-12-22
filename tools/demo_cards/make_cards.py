"""Prints three test cards for the scanner: python make_cards.py

The rows are real entries of CDSCO's October 2026 lists. The cards are props, and say so.
"""

import json
from pathlib import Path

from reportlab.graphics.barcode.qr import QrCodeWidget
from reportlab.graphics.shapes import Drawing
from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A4
from reportlab.lib.units import mm
from reportlab.pdfgen.canvas import Canvas

CARDS = [
    {"brand": "CarePanta D2", "product": "Pantoprazole 20 mg + Domperidone 10 mg PR Tablets", "batch": "ITP25001",
     "maker": "Inducare Pharmaceuticals and Research Foundation"},
    {"brand": "POCLAV M X T", "product": "Amoxycillin and Potassium Clavulanate Tablets IP", "batch": "CT/25/663",
     "maker": "Ciphem Pharma"},
    {"brand": "", "product": "Aspirin Gastro-Resistant Tablets IP 75 mg", "batch": "56002197", "maker": "USV Pvt. Ltd."},
]
WIDTH, HEIGHT = 150 * mm, 78 * mm


def expiry(batch):
    """The expiry printed in the list itself, so the card and the app agree."""
    folder = Path(__file__).parents[2]
    for path in (folder / "app/src/main/assets/demo/new_alert.json", folder / "app/src/main/assets/seed/sample_rows.json"):
        data = json.loads(path.read_text(encoding="utf-8"))
        for alert in data.get("alerts", [data]):
            for row in alert["rows"]:
                if row["batch_raw"].replace(" ", "") == batch:
                    return row["exp"] or ""
    raise SystemExit(f"{batch} is in neither demo file")


def draw(canvas, card, x, y):
    year, month = expiry(card["batch"]).split("-")
    canvas.setFillColor(HexColor("#DDE3E6"))
    canvas.roundRect(x, y, WIDTH, HEIGHT, 5 * mm, stroke=0, fill=1)
    canvas.setFillColor(HexColor("#C62828"))
    canvas.roundRect(x, y + HEIGHT - 11 * mm, WIDTH, 11 * mm, 5 * mm, stroke=0, fill=1)
    canvas.rect(x, y + HEIGHT - 11 * mm, WIDTH, 5 * mm, stroke=0, fill=1)
    canvas.setFillColor(white)
    canvas.setFont("Helvetica-Bold", 15)
    canvas.drawCentredString(x + WIDTH / 2, y + HEIGHT - 7.8 * mm, "DEMO CARD, NOT A MEDICINE")

    canvas.setFillColor(HexColor("#1A1A1A"))
    canvas.setFont("Helvetica-Bold", 17)
    canvas.drawString(x + 7 * mm, y + 54 * mm, card["brand"] or "Aspirin 75 mg")
    canvas.setFont("Helvetica", 8.5)
    canvas.drawString(x + 7 * mm, y + 48.5 * mm, card["product"])
    canvas.setFont("Courier-Bold", 13)
    canvas.drawString(x + 7 * mm, y + 33 * mm, f"B.No. {card['batch']}")
    canvas.drawString(x + 7 * mm, y + 26.5 * mm, f"EXP. {month}/{year}")
    canvas.setFont("Helvetica", 7.5)
    canvas.drawString(x + 7 * mm, y + 8 * mm, card["maker"])

    code = QrCodeWidget(json.dumps({k: card[k] for k in ("brand", "batch", "maker")} | {"exp": f"{month}/{year}"}), barLevel="M")
    left, bottom, right, top = code.getBounds()
    size = 44 * mm
    drawing = Drawing(size, size, transform=[size / (right - left), 0, 0, size / (top - bottom), 0, 0])
    drawing.add(code)
    canvas.setFillColor(white)
    canvas.roundRect(x + WIDTH - 50 * mm, y + 6 * mm, size, size, 2 * mm, stroke=0, fill=1)
    drawing.drawOn(canvas, x + WIDTH - 50 * mm, y + 6 * mm)


def main():
    out = Path(__file__).with_name("demo_cards.pdf")
    canvas = Canvas(str(out), pagesize=A4, invariant=1)
    canvas.setTitle("StripCheck demo cards")
    for i, card in enumerate(CARDS):
        draw(canvas, card, (A4[0] - WIDTH) / 2, A4[1] - (i + 1) * (HEIGHT + 12 * mm))
    canvas.save()
    print(out)


if __name__ == "__main__":
    main()
