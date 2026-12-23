import json
import sqlite3
from pathlib import Path

import pytest

import build_db
import clean
import parse
from normalizer import batch_norm, batch_skeleton

ROOT = Path(__file__).resolve().parents[3]
CASES = json.loads((ROOT / "shared/normalizer_cases.json").read_text())


@pytest.mark.parametrize("case", CASES, ids=lambda c: repr(c["input"]))
def test_shared_normalizer_cases(case):
    assert batch_norm(case["input"]) == case["norm"]
    assert batch_skeleton(case["input"]) == case["skeleton"]


def fake_pdf(path: Path):
    """Laid out like the 2025 central alert: header on page 1 only, wrapped cells, a row split over pages."""
    from reportlab.lib import colors
    from reportlab.lib.pagesizes import A4, landscape
    from reportlab.lib.styles import getSampleStyleSheet
    from reportlab.platypus import PageBreak, Paragraph, SimpleDocTemplate, Table, TableStyle

    small = getSampleStyleSheet()["BodyText"]
    small.fontSize = 7
    grid = TableStyle([("GRID", (0, 0), (-1, -1), 0.5, colors.black)])
    widths = [30, 150, 70, 60, 60, 150, 130, 80]
    cell = lambda rows: [[Paragraph(c, small) for c in r] for r in rows]
    first = Table(cell([
        ["S.No.", "Product/Drug Name", "Batch No.", "Manufacturing Date", "Expiry Date", "Manufactured By", "NSQ Result",
         "Reported by CDSCO Laboratory"],
        ["1.", "Testamol Tablets IP 90 mg (Testamol 90)", "TT-252343", "Mar-2026", "Feb-2028",
         "M/s. Example Bio-Tech Ltd., 65, Test Highway, Roorkee", "Dissolution", "CDL, Kolkata"],
        ["2.", "Samplecillin Capsules IP", "SC/25/663", "11/2025", "04/27", "Sample Pharma, Plot 30", "SPURIOUS", "CDTL, Mumbai"],
    ]), colWidths=widths, style=grid)
    second = Table(cell([
        ["", "250 mg", "", "", "", "Sample Estate, Ahmedabad", "", ""],
        ["3.", "Placebozole Injection", "PB25001", "JAN.2025", "DEC.2026", "Third Labs Pvt. Ltd., Baddi", "Sterility", "RDTL, Guwahati"],
    ]), colWidths=widths, style=grid)
    SimpleDocTemplate(str(path), pagesize=landscape(A4)).build(
        [Paragraph("A. CDSCO/Central Laboratories", small), first, PageBreak(), second])


def test_pdf_with_header_once_and_continued_row(tmp_path):
    fake_pdf(tmp_path / "2026-01_central.pdf")
    rows = parse.parse_file(tmp_path / "2026-01_central.pdf")
    assert [r["batch"] for r in rows] == ["TT-252343", "SC/25/663", "PB25001"]
    assert rows[1]["product"] == "Samplecillin Capsules IP 250 mg"

    first, second, third = (clean.clean_row(r, "central")[0] for r in rows)
    assert (first["product"], first["brand"]) == ("Testamol Tablets IP 90 mg", "Testamol 90")
    assert (first["maker"], first["mfg"], first["exp"]) == ("Example Bio-Tech Ltd", "2026-03", "2028-02")
    assert (second["mfg"], second["exp"], second["is_spurious"]) == ("2025-11", "2027-04", 1)
    assert (third["mfg"], third["exp"], third["is_spurious"]) == ("2025-01", "2026-12", 0)


def test_scanned_page_is_reported_not_guessed(tmp_path):
    from reportlab.pdfgen import canvas
    c = canvas.Canvas(str(tmp_path / "scan.pdf"))
    c.rect(50, 50, 200, 200)
    c.save()
    seen = []
    assert parse.parse_pdf(tmp_path / "scan.pdf", seen.append) == []
    assert "scan" in seen[0]


def test_saved_viewer_page(tmp_path):
    page = tmp_path / "x.html"
    page.write_text("<table><tr><th>S.No</th><th>Name of Product</th><th>Batch No</th><th>Manufacturing Date</th>"
                    "<th>Expiry Date</th><th>Manufactured By</th><th>NSQ Result</th><th>Reporting by Lab/State</th></tr>"
                    "<tr><td>1</td><td>Testamol Tablets (Brand Name : Testa (90))</td><td>T1</td><td>Jan-2026</td><td>Dec-2027</td>"
                    "<td>Example Ltd</td><td>Assay</td><td>CDL</td></tr></table>")
    row, = parse.parse_file(page)
    assert (row["product"], row["brand"], row["batch"], row["lab"]) == ("Testamol Tablets", "Testa (90)", "T1", "CDL")


@pytest.mark.parametrize("text,expected", [
    ("OT-252343", ["OT-252343"]), ("MVRW25002, MVAR25002", ["MVRW25002", "MVAR25002"]),
    ("B.no:\nIEW-1487C, IEW-1487B", ["IEW-1487C", "IEW-1487B"]), ("WZ-4817A&B", ["WZ-4817A", "WZ-4817B"]),
    ("(a) 8DTI2401V (b) 8SLI2401Y", ["8DTI2401V", "8SLI2401Y"]), ("TIC-47,", ["TIC-47"]),
    ("325-864AB;PartA:325-864A,PartB;325-864B", ["325-864AB", "325-864A", "325-864B"]), ("A, B", ["A, B"]),
])
def test_split_batches(text, expected):
    assert clean.split_batches(text) == expected


@pytest.mark.parametrize("text,expected", [
    ("Jun-2025", "2025-06"), ("Jan-25", "2025-01"), ("JAN.2025", "2025-01"), ("06/2025", "2025-06"), ("6/25", "2025-06"),
    ("2025-06", "2025-06"), ("15/06/2025", "2025-06"), ("Not Mentioned", None), ("13/2025", None), ("", None),
])
def test_clean_month(text, expected):
    assert clean.clean_month(text) == expected


@pytest.mark.parametrize("product,brand,expected", [
    ("Ticagrelor Tablets IP 90 mg (Tigamon 90)", "NA", ("Ticagrelor Tablets IP 90 mg", "Tigamon 90")),
    ("Aspirin Gastro-resistant Tablets IP (150mg)", "NA", ("Aspirin Gastro-resistant Tablets IP (150mg)", None)),
    ("(Povidone Iodine Ointment USP 5% W/W)", "NA", ("Povidone Iodine Ointment USP 5% W/W", None)),
    ("Paracetamol Tablets", "Nil", ("Paracetamol Tablets", None)), ("X Tablets", "Brandy", ("X Tablets", "Brandy")),
])
def test_split_brand(product, brand, expected):
    assert clean.split_brand(product, brand) == expected


def test_not_spurious_is_not_spurious():
    assert not clean.is_spurious("state", "Fails dissolution, not spurious")
    assert clean.is_spurious("state", "deemed to be SPURIOUS")
    assert clean.is_spurious("state", "Hence the sample is Spuriou")
    assert clean.is_spurious("state", "Spourios")
    assert not clean.is_spurious("state", "Not Spurious.")


def test_spreadsheet_damaged_batch_goes_to_review():
    assert clean.problem(clean.clean_row({"product": "X", "batch": "2.4E+29", "mfg": "", "exp": "", "maker": "", "result": "",
                                          "lab": ""}, "state")[0])


@pytest.mark.skipif(not (build_db.ASSETS / "database/alerts.db").exists(), reason="alerts.db not built yet")
def test_lost_spaces_come_back():
    assert clean.respace("Azithromycin& Lactic Acid BacillusTablets") == "Azithromycin & Lactic Acid Bacillus Tablets"
    assert clean.respace("Paracetamol TabletsIP 650 mg") == "Paracetamol Tablets IP 650 mg"
    assert clean.respace("Tablets IP 40 mg (B&Z)") == "Tablets IP 40 mg (B&Z)"


def test_shipped_database():
    db = sqlite3.connect(build_db.ASSETS / "database/alerts.db")
    count = lambda sql, *a: db.execute(sql, a).fetchone()[0]
    assert count("PRAGMA user_version") == build_db.latest_schema()["version"]
    assert count("SELECT COUNT(*) FROM alert_rows") == count("SELECT SUM(row_count) FROM alerts") > 4000
    assert count("SELECT COUNT(*) FROM alert_rows WHERE batch_norm = 'OT252343'") == 1
    assert count("SELECT COUNT(*) FROM alert_rows WHERE batch_norm = 'ITTM5001'") == 0, "held back for the live demo"
    assert count("SELECT COUNT(*) FROM alert_rows_fts WHERE alert_rows_fts MATCH 'telmisartan'") > 10
    # A row the app imports later has to be searchable too.
    db.execute("INSERT INTO alert_rows (alert_id, product, brand, batch_raw, batch_norm, batch_skeleton, maker, result, is_spurious, lab) "
               "VALUES (1, 'x', 'Zzbrand', 'b', 'B', '8', 'm', 'r', 0, 'l')")
    assert count("SELECT COUNT(*) FROM alert_rows_fts WHERE alert_rows_fts MATCH 'zzbrand'") == 1
    db.rollback()
