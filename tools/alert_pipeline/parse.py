"""Step 1: turns each source file into raw rows, work/parsed.json.

Reads CDSCO's monthly PDFs, tables saved from its web viewer as JSON, and pages saved as HTML.
"""
import json
import re
import sys
from html.parser import HTMLParser
from pathlib import Path

import sources

FIELDS = ("product", "brand", "batch", "mfg", "exp", "maker", "result", "lab", "remark")

# Order matters: the first pattern that fits a header cell wins.
HEADERS = [
    ("sno", r"^s\.?\s*no|^sr"),
    ("batch", r"batch"),
    ("mfg", r"manufactu\s*ring\s*date|mfg\.?\s*date|date\s*of\s*m"),
    ("exp", r"expiry|exp\.?\s*date"),
    ("maker", r"manufactured\s*by|manufacturer"),
    ("result", r"result|reason"),
    ("lab", r"laborator|reporting\s*by|reported\s*by|^lab$"),
    ("product", r"product|drug\s*name|name\s*of|medicine"),
]


def squash(text) -> str:
    return re.sub(r"\s+", " ", str(text or "")).strip()


def map_header(cells) -> dict[str, int] | None:
    """Column name -> position, or None when this row is not the header."""
    found: dict[str, int] = {}
    for i, cell in enumerate(cells):
        text = squash(cell).lower()
        for name, pattern in HEADERS:
            if name not in found and re.search(pattern, text):
                found[name] = i
                break
    return found if {"batch", "product", "maker", "result"} <= found.keys() else None


def rows_from_table(table, header):
    """Yields (header, row) and joins continuation rows, which have an empty S.No., to the row above."""
    rows: list[dict] = []
    for cells in table:
        new = map_header(cells)
        if new:
            header = new
            continue
        if not header:
            continue
        get = lambda name: squash(cells[header[name]]) if name in header and header[name] < len(cells) else ""
        row = {f: get(f) for f in FIELDS}
        if not any(row.values()):
            continue
        rows.append({"continues": "sno" in header and not get("sno"), **row})
    return header, rows


def words_table(page, edges):
    """Fallback for a page with text but no ruled lines: group words by the header's column edges."""
    lines: dict[int, list] = {}
    for w in page.extract_words():
        lines.setdefault(round(w["top"] / 3), []).append(w)
    table = []
    for _, words in sorted(lines.items()):
        cells = [""] * (len(edges) - 1)
        for w in sorted(words, key=lambda w: w["x0"]):
            mid = (w["x0"] + w["x1"]) / 2
            for i in range(len(edges) - 1):
                if edges[i] <= mid < edges[i + 1]:
                    cells[i] = f"{cells[i]} {w['text']}".strip()
                    break
        table.append(cells)
    return table


def parse_pdf(path: Path, log=print) -> list[dict]:
    import pdfplumber

    lines = {"vertical_strategy": "lines", "horizontal_strategy": "lines"}
    header, edges, out = None, None, []
    with pdfplumber.open(path) as pdf:
        for number, page in enumerate(pdf.pages, 1):
            if not (page.extract_text() or "").strip():
                log(f"{path.name} page {number}: no text at all, looks like a scan. Skipped, enter it by hand.")
                continue
            tables = page.extract_tables(lines)
            found = page.find_tables(lines)
            if found and found[0].rows:
                widest = max(found[0].rows, key=lambda r: sum(c is not None for c in r.cells))
                xs = sorted({c[0] for c in widest.cells if c} | {c[2] for c in widest.cells if c})
                edges = xs if len(xs) > 2 else edges
            if not tables:
                if not (header and edges):
                    log(f"{path.name} page {number}: no table and no earlier header. Skipped.")
                    continue
                log(f"{path.name} page {number}: no ruled table, read by column position.")
                tables = [words_table(page, edges)]
            for table in tables:
                header, rows = rows_from_table(table, header)
                for row in rows:
                    if row.pop("continues") and out:
                        for f in FIELDS:
                            out[-1][f] = squash(f"{out[-1][f]} {row[f]}")
                    else:
                        out.append(row)
    return out


def parse_portal(path: Path) -> list[dict]:
    out = []
    for r in json.loads(path.read_text(encoding="utf-8"))["aaData"]:
        out.append({
            "product": squash(r.get("str_product_name") or r.get("product_name_from_dtl")),
            "brand": squash(r.get("str_brand_name")),
            "batch": str(r.get("str_batch_no") or "").strip(),
            "mfg": squash(r.get("dt_manufacturing_date")),
            "exp": squash(r.get("dt_expiry_date")),
            "maker": str(r.get("str_manufactured_by") or "").strip(),
            "result": squash(r.get("str_nsq_result")),
            "lab": squash(r.get("str_reported_by_lab_or_state")),
            "remark": squash(r.get("str_nsq_remarks")),
        })
    return out


class _Tables(HTMLParser):
    def __init__(self):
        super().__init__()
        self.tables, self._row, self._cell = [], None, None

    def handle_starttag(self, tag, attrs):
        if tag == "table":
            self.tables.append([])
        elif tag == "tr" and self.tables:
            self._row = []
            self.tables[-1].append(self._row)
        elif tag in ("td", "th") and self._row is not None:
            self._cell = []
        elif tag == "br" and self._cell is not None:
            self._cell.append(" ")

    def handle_endtag(self, tag):
        if tag in ("td", "th") and self._cell is not None:
            self._row.append(squash("".join(self._cell)))
            self._cell = None

    def handle_data(self, data):
        if self._cell is not None:
            self._cell.append(data)


def parse_html(path: Path) -> list[dict]:
    reader = _Tables()
    reader.feed(path.read_text(encoding="utf-8", errors="replace"))
    out = []
    for table in reader.tables:
        _, rows = rows_from_table(table, None)
        for row in rows:
            row.pop("continues")
            brand = re.search(r"\(Brand Name\s*:\s*(.*)\)\s*$", row["product"])
            if brand:
                row["brand"], row["product"] = brand.group(1).strip(), row["product"][:brand.start()].strip()
            out.append(row)
    return out


def parse_file(path: Path) -> list[dict]:
    return {".pdf": parse_pdf, ".json": parse_portal, ".html": parse_html}[path.suffix.lower()](path)


def main() -> None:
    sources.WORK.mkdir(exist_ok=True)
    parsed = []
    for s in sources.load():
        rows = parse_file(s.path)
        parsed.append({"source": vars(s), "rows": rows})
        print(f"{s.file}: {len(rows)} rows")
        if not rows:
            sys.exit(f"{s.file} gave no rows")
    (sources.WORK / "parsed.json").write_text(json.dumps(parsed, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
