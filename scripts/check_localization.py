"""Validate the Android resource contract for supported app locales.

The default resource tree is the source of truth. Every string exposed there must
have an English value so a locale switch never falls back to a hidden runtime
translation table or silently displays Chinese text.
"""

from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"


def read_keys(directory: Path) -> tuple[set[str], list[str]]:
    keys: set[str] = set()
    duplicates: list[str] = []
    for path in sorted(directory.glob("*.xml")):
        tree = ET.parse(path)
        for node in tree.findall(".//string"):
            name = node.get("name")
            if not name:
                continue
            if name in keys:
                duplicates.append(f"{directory.name}/{name} ({path.name})")
            keys.add(name)
    return keys, duplicates


def main() -> int:
    default, default_duplicates = read_keys(ROOT / "values")
    english, english_duplicates = read_keys(ROOT / "values-en")
    missing = sorted(default - english)
    extra = sorted(english - default)
    errors: list[str] = []
    if default_duplicates:
        errors.append("duplicate default string resources: " + ", ".join(default_duplicates))
    if english_duplicates:
        errors.append("duplicate English string resources: " + ", ".join(english_duplicates))
    if missing:
        errors.append("missing English resources: " + ", ".join(missing))
    if extra:
        errors.append("English resources without a default value: " + ", ".join(extra))
    if errors:
        print("Localization check failed")
        for error in errors:
            print(f"- {error}")
        return 1
    print(f"Localization check passed: {len(default)} string resources have English values")
    return 0


if __name__ == "__main__":
    sys.exit(main())
