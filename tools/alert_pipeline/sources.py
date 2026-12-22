"""The list of alert files the pipeline knows about (sources.csv)."""
import csv
from dataclasses import dataclass
from pathlib import Path

HERE = Path(__file__).resolve().parent
RAW = HERE / "raw"
PDFS = HERE / "pdfs"
WORK = HERE / "work"
SOURCES = HERE / "sources.csv"

MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August",
          "September", "October", "November", "December"]
CDSCO_PAGE = "https://cdsco.gov.in/opencms/opencms/en/Notifications/nsq-drugs/"


@dataclass
class Source:
    file: str
    title: str
    month: str
    kind: str
    url: str
    ship: str            # "bundle": inside the APK. "feed": monthly update only.
    reported_total: str  # total in the news coverage of that alert, when known

    @property
    def path(self) -> Path:
        for base in (RAW, PDFS):
            if (base / self.file).exists():
                return base / self.file
        raise FileNotFoundError(f"{self.file} is in sources.csv but not in raw/ or pdfs/")


def month_name(month: str) -> str:
    y, m = month.split("-")
    return f"{MONTHS[int(m) - 1]} {y}"


def title_for(month: str, kind: str) -> str:
    label = {"central": "CDSCO NSQ Alert, central laboratories",
             "state": "CDSCO State NSQ Alert",
             "spurious": "CDSCO list of spurious drugs"}[kind]
    return f"{label}, {month_name(month)}"


def load() -> list[Source]:
    with SOURCES.open(newline="", encoding="utf-8") as f:
        return [Source(**row) for row in csv.DictReader(f)]
