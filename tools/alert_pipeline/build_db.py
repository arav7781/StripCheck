"""Step 3: writes the files the app uses.

  app/src/main/assets/database/alerts.db    alerts marked "bundle" in sources.csv
  app/src/main/assets/seed/sample_rows.json fallback rows when alerts.db is missing
  app/src/main/assets/demo/new_alert.json   the alert held back for "Load new alert"
  feed/alerts_<month>_<kind>.json + index.json   monthly updates the app downloads

The table definitions come from the schema Room exports when the app is built, so the file always
matches what createFromAsset expects. After changing an entity: build the app, then run this again.
"""
import hashlib
import json
import sqlite3
from pathlib import Path

import sources

ROOT = sources.HERE.parents[1]
ASSETS = ROOT / "app/src/main/assets"
SCHEMAS = ROOT / "app/schemas/com.stripcheck.app.data.db.AppDatabase"
FEED = ROOT / "feed"
DEMO = ("2026-10", "state")
DEMO_BATCHES = ["ITP25001", "CT25663", "ITTM5001", "56002197", "OT252343", "STS190", "25180633"]

ROW = ["product", "brand", "batch_raw", "batch_norm", "batch_skeleton", "maker", "mfg", "exp", "result",
       "is_spurious", "lab", "state"]


def alert_json(alert: dict, rows: list[dict] | None = None) -> dict:
    s = alert["source"]
    return {"month": s["month"], "kind": s["kind"], "title": s["title"], "source_url": s["url"],
            "rows": [{k: r[k] for k in ROW} for r in (rows if rows is not None else alert["rows"])]}


def dump(path: Path, data) -> bytes:
    path.parent.mkdir(parents=True, exist_ok=True)
    body = (json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n").encode()
    path.write_bytes(body)
    return body


def latest_schema() -> dict:
    files = sorted(SCHEMAS.glob("*.json"), key=lambda p: int(p.stem))
    if not files:
        raise SystemExit(f"No Room schema in {SCHEMAS}. Build the app once first.")
    return json.loads(files[-1].read_text())["database"]


def write_db(path: Path, alerts: list[dict], schema: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.unlink(missing_ok=True)
    db = sqlite3.connect(path)
    for entity in schema["entities"]:
        name = entity["tableName"]
        db.execute(entity["createSql"].replace("${TABLE_NAME}", name))
        for index in entity.get("indices") or []:
            db.execute(index["createSql"].replace("${TABLE_NAME}", name))
    for alert_id, alert in enumerate(alerts, 1):
        s = alert["source"]
        db.execute("INSERT INTO alerts (id, month, kind, title, source_url, row_count) VALUES (?,?,?,?,?,?)",
                   (alert_id, s["month"], s["kind"], s["title"], s["url"], len(alert["rows"])))
        db.executemany(f"INSERT INTO alert_rows (alert_id, {', '.join(ROW)}) VALUES ({', '.join('?' * (len(ROW) + 1))})",
                       [[alert_id, *(r[k] for k in ROW)] for r in alert["rows"]])
        db.execute("INSERT INTO imported_months (month, kind, sha256, imported_at) VALUES (?,?,?,0)",
                   (s["month"], s["kind"], "bundled"))
    db.execute("INSERT INTO alert_rows_fts(alert_rows_fts) VALUES ('rebuild')")
    # These keep the search table in step when the app imports a list. Room makes them only for an empty
    # database, not for one that comes from an asset.
    for entity in schema["entities"]:
        for trigger in entity.get("contentSyncTriggers") or []:
            db.execute(trigger)
    db.execute(f"PRAGMA user_version = {schema['version']}")
    db.commit()
    db.execute("VACUUM")
    db.close()


def main() -> None:
    alerts = json.loads((sources.WORK / "clean.json").read_text(encoding="utf-8"))
    alerts.sort(key=lambda a: (a["source"]["month"], a["source"]["kind"]))
    bundle = [a for a in alerts if a["source"]["ship"] == "bundle"]
    feed = [a for a in alerts if a["source"]["ship"] == "feed"]

    index = []
    for a in feed:
        s = a["source"]
        name = f"alerts_{s['month']}_{s['kind']}.json"
        body = dump(FEED / name, alert_json(a))
        index.append({"month": s["month"], "kind": s["kind"], "file": name, "rows": len(a["rows"]),
                      "sha256": hashlib.sha256(body).hexdigest()})
    dump(FEED / "index.json", {"alerts": index})

    demo = next(a for a in alerts if (a["source"]["month"], a["source"]["kind"]) == DEMO)
    dump(ASSETS / "demo/new_alert.json", alert_json(demo))

    seed = []
    for a in alerts:
        if a["source"]["month"] == DEMO[0] and a["source"]["kind"] in ("central", "state"):
            wanted = [r for r in a["rows"] if r["batch_norm"] in DEMO_BATCHES]
            others = [r for r in a["rows"] if r["batch_norm"] not in DEMO_BATCHES][:10]
            seed.append(alert_json(a, wanted + others))
    dump(ASSETS / "seed/sample_rows.json", {"alerts": seed})

    print(f"feed: {len(feed)} alerts, demo: {len(demo['rows'])} rows, seed: {sum(len(s['rows']) for s in seed)} rows")
    if not list(SCHEMAS.glob("*.json")):
        raise SystemExit(f"alerts.db not written: no Room schema in {SCHEMAS} yet. Build the app once first.")
    write_db(ASSETS / "database/alerts.db", bundle, latest_schema())
    print(f"alerts.db: {len(bundle)} alerts, {sum(len(a['rows']) for a in bundle)} rows, "
          f"{(ASSETS / 'database/alerts.db').stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
