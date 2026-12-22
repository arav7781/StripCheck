"""Writes shared/normalizer_cases.json, 50 input/output pairs used by the Python and Kotlin tests.

The expected values are written out by hand, not computed, so the file can catch a bug in either side.
"""
import json
from pathlib import Path

CASES = [
    ("OT-252343", "OT252343", "0T252343"), ("ot 252343", "OT252343", "0T252343"),
    ("0T-252343", "0T252343", "0T252343"), ("CT/25/663", "CT25663", "CT25663"),
    ("ct.25.663", "CT25663", "CT25663"), ("ITP25001", "ITP25001", "1TP25001"),
    ("ITP2500l", "ITP2500L", "1TP25001"), ("ITTM5001", "ITTM5001", "1TTM5001"),
    ("56002197", "56002197", "56002197"), ("STS-190", "STS190", "5T5190"),
    ("25180633", "25180633", "25180633"), ("XYZ12345", "XYZ12345", "XY212345"),
    ("  ABC 123  ", "ABC123", "A8C123"), ("B#4471", "B4471", "84471"),
    ("GTF_2281A", "GTF2281A", "6TF2281A"), ("531-761", "531761", "531761"),
    ("EMT-24185", "EMT24185", "EMT24185"), ("ZP26C031", "ZP26C031", "2P26C031"),
    ("GTH1128A", "GTH1128A", "6TH1128A"), ("GT60004", "GT60004", "6T60004"),
    ("VHL2504012", "VHL2504012", "VH12504012"), ("GBL25085", "GBL25085", "68125085"),
    ("2508000965", "2508000965", "2508000965"), ("BT605253A", "BT605253A", "8T605253A"),
    ("2KU6L012", "2KU6L012", "2KU61012"), ("24440478", "24440478", "24440478"),
    ("q-100", "Q100", "0100"), ("d-100", "D100", "0100"), ("o-100", "O100", "0100"),
    ("i1L", "I1L", "111"), ("z2Z", "Z2Z", "222"), ("s5S", "S5S", "555"),
    ("b8B", "B8B", "888"), ("g6G", "G6G", "666"), ("A/B-C.D_E#F", "ABCDEF", "A8C0EF"),
    ("tab\there", "TABHERE", "TA8HERE"), ("line\nbreak", "LINEBREAK", "11NE8REAK"),
    ("nb\u00a0sp", "NBSP", "N85P"), ("en\u2013dash", "ENDASH", "EN0A5H"),
    ("minus\u22121", "MINUS1", "M1NU51"), ("", "", ""), ("---", "", ""),
    ("AX&P-5", "AX&P5", "AX&P5"), ("(a)12", "(A)12", "(A)12"),
    ("PUN45", "PUN45", "PUN45"), ("3780", "3780", "3780"),
    ("TST 23 01", "TST2301", "T5T2301"), ("MKLD-25026", "MKLD25026", "MK1025026"),
    ("WZ-4817A", "WZ4817A", "W24817A"), ("SLG25277", "SLG25277", "51625277"),
]

if __name__ == "__main__":
    assert len(CASES) == 50, len(CASES)
    out = Path(__file__).resolve().parents[2] / "shared" / "normalizer_cases.json"
    out.write_text(json.dumps([{"input": a, "norm": b, "skeleton": c} for a, b, c in CASES], ensure_ascii=False, indent=1) + "\n")
    print(out, len(CASES))
