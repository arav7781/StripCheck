"""Step 2: tidies parsed rows into work/clean.json and lists doubtful ones in work/needs_review.csv.

    python clean.py          rules only
    python clean.py --llm    also asks Groq to repair the doubtful rows (key from GROQ_API_KEY)
"""
import csv
import json
import os
import re
import sys
import urllib.request

import sources
from normalizer import batch_norm, batch_skeleton
from parse import squash

MONTHS = {m[:3].lower(): i for i, m in enumerate(sources.MONTHS, 1)}
EMPTY = {"", "na", "n/a", "nil", "none", "not mentioned", "not applicable", "-", "--", "notmentioned"}
MAX_BATCH = 20
SPURIOUS = r"\bsp(?:u|ou)r(?:iou|io|iu|ou)s?\b"

# Text in brackets that describes the medicine and is not its brand.
NOT_BRAND = re.compile(
    r"^\W*$|^[\d.,\s]*(mg|mcg|ml|gm?|iu|%|w/v|w/w)\b|\d\s*(mg|mcg|ml|iu|%)\W*$|vitamin|use only|coated|release|"
    r"^(ip|bp|usp|gr|pr|sr|er|dr|ec|vet|veterinary|sterile|i\.?p\.?|as .*|for .*|each .*|contains .*)\W*$", re.I)

STATES = ["Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chandigarh", "Chhattisgarh", "Delhi", "Goa",
          "Gujarat", "Haryana", "Himachal Pradesh", "Jammu", "Jharkhand", "Karnataka", "Kashmir", "Kerala", "Ladakh",
          "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Puducherry",
          "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura", "Uttar Pradesh", "Uttarakhand",
          "West Bengal"]


def clean_month(text: str) -> str | None:
    """Jun-2025, JUN.25, 06/2025, 6-25 and 2025-06 all become 2025-06."""
    text = squash(text).lower()
    if re.fullmatch(r"\d{4}-\d{2}", text):
        year, month = text.split("-")
    elif m := re.search(r"([a-z]{3})[a-z]*\W*(\d{4}|\d{2})\b", text):
        month, year = MONTHS.get(m[1]), m[2]
    elif m := re.search(r"\b(?:\d{1,2}[/.\-])?(\d{1,2})[/.\-](\d{4}|\d{2})\b", text):
        month, year = m[1], m[2]
    else:
        return None
    if not month or not 1 <= int(month) <= 12:
        return None
    year = int(year) + (2000 if int(year) < 100 else 0)
    return f"{year}-{int(month):02d}"


def respace(name: str) -> str:
    """Puts back spaces that the source lost: "BacillusTablets", "TabletsIP", "Azithromycin& Lactic"."""
    name = re.sub(r"(?<=[a-z])(?=(?:Tablets?|Capsules?|Injection|Syrup|Suspension)(?:IP|BP|USP)?\b)", " ", name)
    name = re.sub(r"(?<=Tablets|apsules)(?=(?:IP|BP|USP)\b)", " ", name)
    return re.sub(r"(?<=[a-z]{3})\s*&\s*(?=[A-Z])", " & ", name)


def split_brand(product: str, brand: str) -> tuple[str, str | None]:
    if m := re.fullmatch(r"\(([^()]+)\)", product):  # the whole name is in brackets
        product = m[1].strip()
    brand = squash(brand).strip("[]() ") if squash(brand).strip("[]() ").lower() not in EMPTY else ""
    if brand:
        return product, brand
    m = re.search(r"\s*\(([^()]{2,60})\)\s*\.?$", product)
    if m and not NOT_BRAND.search(m[1]):
        return product[:m.start()].strip(), m[1].strip()
    return product, None


def clean_maker(text: str) -> str:
    text = squash(re.sub(r"^\W*(m/s|mls|m\\s|messrs)\b[\s.:]*", "", squash(text), flags=re.I))
    text = re.split(r"\s*[,;]\s*|\s*\(?\ba unit of\b|\s+(?:vill|village|plot|mauza|khasra|at unit|mfg for)\b", text,
                    maxsplit=1, flags=re.I)[0]
    m = re.match(r"(.*?\b(?:ltd|limited|llp)\b\.?)", text, re.I)
    return (m[1] if m else text).strip(" .:-") or "Not stated"


def split_batches(text: str) -> list[str]:
    """One cell sometimes holds two batches ("MVRW25002, MVAR25002"). Each becomes its own row."""
    text = squash(re.sub(r"^\s*(b(atch)?|lot)\.?\s*no\.?\s*[:.\-]*", "", squash(text), flags=re.I)).strip(" ,;:")
    if m := re.fullmatch(r"(.*\d)([A-Z])\s*&\s*([A-Z])", text):
        return [m[1] + m[2], m[1] + m[3]]
    parts = [p.strip() for p in re.split(r"[,;:]|\([ab]\)", text)]
    parts = [p for p in parts if p and not re.fullmatch(r"part\s*[a-z]", p, re.I)]
    good = [p for p in parts if re.search(r"\d", p) and len(batch_norm(p)) >= 4]
    return list(dict.fromkeys(good)) if len(good) > 1 and len(good) == len(parts) else [text]


def is_spurious(kind: str, text: str) -> bool:
    """Lists also write "Spourios" (18241408A, September 2025) and "Spuriou" (B95Y032, September 2026)."""
    text = re.sub(rf"\b(not|non)[\s-]+{SPURIOUS}", "", text, flags=re.I)
    return kind == "spurious" or bool(re.search(SPURIOUS, text, re.I))


def find_state(lab: str) -> str | None:
    return next((s for s in STATES if s.lower() in lab.lower()), None)


def clean_row(raw: dict, kind: str) -> list[dict]:
    product, brand = split_brand(squash(raw["product"]), raw.get("brand", ""))
    product, brand = respace(product), respace(brand) if brand else None
    result = squash(raw["result"])
    if raw.get("remark"):
        result = squash(f"{result.rstrip('.')}. {raw['remark']}")
    row = {
        "product": product, "brand": brand, "maker": clean_maker(raw["maker"]),
        "mfg": clean_month(raw["mfg"]), "exp": clean_month(raw["exp"]),
        "result": result or "Not stated", "is_spurious": int(is_spurious(kind, result)),
        "lab": squash(raw["lab"]) or "Not stated", "state": find_state(squash(raw["lab"])) if kind == "state" else None,
    }
    return [{**row, "batch_raw": b, "batch_norm": batch_norm(b), "batch_skeleton": batch_skeleton(b)}
            for b in split_batches(raw["batch"])]


def problem(row: dict) -> str | None:
    if not row["batch_norm"]:
        return "no batch"
    if len(row["batch_raw"]) > MAX_BATCH:
        return "batch longer than 20 characters"
    if re.fullmatch(r"[\d.]+E\+\d+", row["batch_raw"]):
        return "batch was turned into a number by a spreadsheet"
    if not row["product"]:
        return "no product"
    return None


def repair_with_llm(raw: dict) -> dict | None:
    """Asks Groq to re-split one broken row. Answers are cached so a rebuild costs nothing."""
    key = os.environ.get("GROQ_API_KEY") or sys.exit("--llm needs GROQ_API_KEY in the environment")
    cache_file = sources.HERE / "llm_cache.json"
    cache = json.loads(cache_file.read_text()) if cache_file.exists() else {}
    prompt = json.dumps(raw, ensure_ascii=False, sort_keys=True)
    if prompt not in cache:
        body = {
            "model": "openai/gpt-oss-120b", "temperature": 0, "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content":
                    "This is one row of an Indian drug alert table whose cells were split wrongly. Return only JSON "
                    "with the keys product, brand, batch, mfg, exp, maker, result, lab. Copy text exactly from the "
                    "input. Never invent or complete a batch number: use \"\" when it is not there."},
                {"role": "user", "content": prompt}]}
        request = urllib.request.Request(
            "https://api.groq.com/openai/v1/chat/completions", data=json.dumps(body).encode(),
            headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"})
        with urllib.request.urlopen(request, timeout=60) as response:
            cache[prompt] = json.loads(json.load(response)["choices"][0]["message"]["content"])
        cache_file.write_text(json.dumps(cache, ensure_ascii=False, indent=1))
    fixed = {f: str(cache[prompt].get(f) or "") for f in raw}
    # A batch the model did not copy from the row is not a batch.
    source = batch_norm(" ".join(map(str, raw.values())))
    return fixed if fixed["batch"] and batch_norm(fixed["batch"]) in source else None


def main(use_llm: bool) -> None:
    alerts, review = [], []
    for item in json.loads((sources.WORK / "parsed.json").read_text(encoding="utf-8")):
        s, rows = item["source"], []
        for raw in item["rows"]:
            cleaned = clean_row(raw, s["kind"])
            bad = next((p for p in map(problem, cleaned) if p), None)
            if bad and use_llm and (fixed := repair_with_llm(raw)):
                cleaned = clean_row(fixed, s["kind"])
                bad = next((p for p in map(problem, cleaned) if p), None)
            if bad:
                review.append({"file": s["file"], "why": bad, **raw})
            else:
                rows += cleaned
        alerts.append({"source": s, "rows": rows, "parsed": len(item["rows"])})
    (sources.WORK / "clean.json").write_text(json.dumps(alerts, ensure_ascii=False), encoding="utf-8")
    with (sources.WORK / "needs_review.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, ["file", "why", "product", "brand", "batch", "mfg", "exp", "maker", "result", "lab", "remark"])
        writer.writeheader()
        writer.writerows(review)
    print(f"{sum(len(a['rows']) for a in alerts)} clean rows, {len(review)} in work/needs_review.csv")


if __name__ == "__main__":
    main("--llm" in sys.argv[1:])
