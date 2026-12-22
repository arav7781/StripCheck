"""Downloads monthly tables from CDSCO's public NSQ viewer into raw/ and lists them in sources.csv.

    python fetch_cdsco.py 2026-11            one month
    python fetch_cdsco.py 2026-10 2026-11    several months

The viewer is the table framed at cdsco.gov.in > Notifications > NSQ Alerts. If the site is not
reachable from your network, save the monthly PDF into pdfs/ instead and add a line to sources.csv.
"""
import csv
import json
import sys
import time
import urllib.parse
import urllib.request

import sources

BASE = "https://cdscoonline.gov.in/CDSCO/"
SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]


def decode(body: bytes) -> dict:
    # The portal sends Windows-1252 without saying so.
    try:
        text = body.decode("utf-8")
    except UnicodeDecodeError:
        text = body.decode("cp1252", errors="replace")
    data = json.loads(text)
    return json.loads(data) if isinstance(data, str) else data


def fetch(month: str, kind: str) -> list[dict]:
    y, m = month.split("-")
    endpoint, source, tab = {
        "central": ("filteredNsqDrugTable", "CDL", "nsq"),
        "state": ("filteredNsqDrugTable", "State", "nsq"),
        "spurious": ("filteredSpuriousDrugTable", "All", "spurious"),
    }[kind]
    query = urllib.parse.urlencode({"month": f"{SHORT[int(m) - 1]}-{y}", "source": source, "tab": tab})
    request = urllib.request.Request(f"{BASE}{endpoint}?{query}", headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(request, timeout=40) as response:
        return decode(response.read())["aaData"]


def main(months: list[str]) -> None:
    known = {s.file for s in sources.load()} if sources.SOURCES.exists() else set()
    for month in months:
        for kind in ("central", "state", "spurious"):
            rows = fetch(month, kind)
            name = f"{month}_{kind}.json"
            print(f"{name}: {len(rows)} rows")
            if rows:
                (sources.RAW / name).write_text(json.dumps({"aaData": rows}, ensure_ascii=False, indent=0), encoding="utf-8")
                if name not in known:
                    with sources.SOURCES.open("a", newline="", encoding="utf-8") as f:
                        csv.writer(f).writerow([name, sources.title_for(month, kind), month, kind, sources.CDSCO_PAGE, "feed", ""])
            time.sleep(1)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1:])
