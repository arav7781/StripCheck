"""Step 4: a report for a person to read before shipping. Fails when a row lacks a batch or month.

    python check.py              counts for every file
    python check.py 2026-10      also 10 random rows from each file of that month
"""
import json
import random
import sys

import sources
from normalizer import batch_norm, batch_skeleton


def main(show: set[str]) -> None:
    errors = 0
    print(f"{'file':28}{'parsed':>8}{'clean':>8}{'news':>7}")
    for a in json.loads((sources.WORK / "clean.json").read_text(encoding="utf-8")):
        s = a["source"]
        note = ""
        if s["reported_total"] and int(s["reported_total"]) != a["parsed"]:
            # States keep sending results after the first news story, so more rows is normal and fewer is not.
            note = "  later additions" if a["parsed"] > int(s["reported_total"]) else "  FEWER THAN REPORTED, check"
        print(f"{s['file']:28}{a['parsed']:>8}{len(a['rows']):>8}{s['reported_total'] or '-':>7}{note}")
        for r in a["rows"]:
            if not r["batch_norm"] or not s["month"]:
                errors += 1
                print("  missing batch or month:", r)
            if (batch_norm(r["batch_raw"]), batch_skeleton(r["batch_raw"])) != (r["batch_norm"], r["batch_skeleton"]):
                errors += 1
                print("  stale batch key:", r)
        if s["month"] in show:
            for r in random.sample(a["rows"], min(10, len(a["rows"]))):
                print(f"    {r['batch_raw']:<16}{r['product'][:48]:<50}{r['maker'][:32]:<34}{r['result'][:50]}")
    if errors:
        sys.exit(f"{errors} rows failed the check")
    print("Every row has a batch and a month.")


if __name__ == "__main__":
    main(set(sys.argv[1:]))
