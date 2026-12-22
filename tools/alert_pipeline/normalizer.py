"""Batch keys. Must stay identical to BatchNormalizer.kt.

Both sides are checked against shared/normalizer_cases.json.
"""

# Spaces (including the odd ones PDFs and web pages contain), dashes, / . _ and #
_REMOVE = set(
    " \t\r\n\u00a0\u2007\u202f\u200b\ufeff"
    "-\u2010\u2011\u2012\u2013\u2014\u2015\u2212"
    "/._#"
)

_FOLD = {"O": "0", "Q": "0", "D": "0", "I": "1", "L": "1", "Z": "2", "S": "5", "B": "8", "G": "6"}


def batch_norm(raw: str) -> str:
    return "".join(c for c in raw.upper() if c not in _REMOVE)


def batch_skeleton(raw: str) -> str:
    return "".join(_FOLD.get(c, c) for c in batch_norm(raw))
