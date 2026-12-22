# Alert pipeline

Turns CDSCO's monthly lists into the files the app uses.

```
cd tools/alert_pipeline
python -m pip install -r requirements.txt
python fetch_cdsco.py 2026-12     # one month from CDSCO's public NSQ viewer into raw/, with a line in sources.csv
python parse.py                   # raw/ and pdfs/ to work/parsed.json
python clean.py                   # work/clean.json and needs_review.csv
python check.py                   # rows per list; fails if a row has no batch or month
python build_db.py                # alerts.db, seed and demo files, feed/
python -m pytest tests
```

- **Site blocked?** Save the PDF in your browser as `pdfs/2026-12_central.pdf` (or `_state`, `_spurious`) and add its line to
  `sources.csv`. `parse.py` reads PDFs, saved web pages and the viewer's JSON.
- **`ship` in `sources.csv`** is `bundle` for lists inside the APK and `feed` for lists the app downloads. Set a new month to
  `feed`; installed apps pick it up within a day of the push to `main`.
- **`needs_review.csv`** holds rows that look broken. Compare them with the source. `clean.py --llm` asks Groq about only
  those rows, with the key from `GROQ_API_KEY`.
- **`build_db.py`** reads the table definitions from `app/schemas`, which a build of the app writes. Without them it makes
  everything except `alerts.db`.
- **The October 2026 state list** is left out of `alerts.db` on purpose. It is the list the live demo loads.
