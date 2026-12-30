"""Analyze Release APK ZIP breakdown, compare against a Release baseline, and flag abnormal growth."""
from __future__ import annotations

import argparse
from dataclasses import dataclass
import hashlib
import json
from pathlib import Path
import sys
import zipfile

CATEGORY_ORDER = (
    "dex",
    "resources.arsc",
    "res/images",
    "res/other",
    "assets",
    "lib",
    "manifest",
    "META-INF",
    "other",
)

IMAGE_SUFFIXES = (".webp", ".png", ".jpg", ".jpeg", ".gif")
DEFAULT_WARN_TOTAL_KIB = 256
DEFAULT_WARN_CATEGORY_KIB = 128


def categorize_entry(filename: str) -> str:
    lower = filename.lower()
    if lower.endswith(".dex"):
        return "dex"
    if filename == "resources.arsc":
        return "resources.arsc"
    if filename == "AndroidManifest.xml":
        return "manifest"
    if filename.startswith("res/"):
        if lower.endswith(IMAGE_SUFFIXES):
            return "res/images"
        return "res/other"
    if filename.startswith("assets/"):
        return "assets"
    if filename.startswith("lib/"):
        return "lib"
    if filename.startswith("META-INF/"):
        return "META-INF"
    return "other"


def looks_like_debug_apk(apk_path: Path, zip_names: list[str]) -> str | None:
    name_lower = apk_path.name.lower()
    if "debug" in name_lower:
        return f"APK filename indicates a Debug build ({apk_path.name})"
    # Multi-dex unshrunk debug APKs typically carry >4 dex files or debug-only metadata.
    dex_files = [n for n in zip_names if n.lower().endswith(".dex")]
    if len(dex_files) >= 6:
        return f"APK contains {len(dex_files)} DEX files, which looks like an unminified Debug APK"
    return None


def analyze_apk(apk_path: Path, *, allow_debug: bool = False, top_n: int = 10) -> dict:
    if not apk_path.is_file():
        raise FileNotFoundError(f"APK not found: {apk_path}")

    apk_bytes = apk_path.stat().st_size
    sha256 = hashlib.sha256()
    with apk_path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            sha256.update(chunk)

    categories: dict[str, dict[str, int]] = {
        cat: {"count": 0, "compressed_bytes": 0, "uncompressed_bytes": 0}
        for cat in CATEGORY_ORDER
    }
    entries: list[tuple[int, int, str, str]] = []
    zip_names: list[str] = []

    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            zip_names.append(info.filename)
            cat = categorize_entry(info.filename)
            bucket = categories[cat]
            bucket["count"] += 1
            bucket["compressed_bytes"] += info.compress_size
            bucket["uncompressed_bytes"] += info.file_size
            entries.append((info.compress_size, info.file_size, info.filename, cat))

    debug_reason = looks_like_debug_apk(apk_path, zip_names)
    if debug_reason and not allow_debug:
        raise ValueError(
            f"Refusing to report/compare Debug APK against Release baseline: {debug_reason}. "
            "Build :app:assembleRelease instead."
        )

    entries.sort(key=lambda item: (-item[0], -item[1], item[2]))
    top_entries = [
        {
            "name": name,
            "category": cat,
            "compressed_bytes": comp,
            "uncompressed_bytes": raw,
        }
        for comp, raw, name, cat in entries[:top_n]
    ]

    return {
        "schema_version": 1,
        "build_type": "debug" if debug_reason else "release",
        "apk_name": apk_path.name,
        "apk_bytes": apk_bytes,
        "sha256": sha256.hexdigest(),
        "zip_compressed_bytes": sum(c["compressed_bytes"] for c in categories.values()),
        "zip_uncompressed_bytes": sum(c["uncompressed_bytes"] for c in categories.values()),
        "categories": categories,
        "top_entries": top_entries,
    }


@dataclass(frozen=True)
class SizeComparison:
    total_delta_bytes: int
    category_deltas: dict[str, int]
    warnings: list[str]


def compare_reports(
    current: dict,
    baseline: dict,
    *,
    warn_total_kib: int = DEFAULT_WARN_TOTAL_KIB,
    warn_category_kib: int = DEFAULT_WARN_CATEGORY_KIB,
) -> SizeComparison:
    if current.get("build_type") != "release" or baseline.get("build_type") != "release":
        raise ValueError(
            f"Cannot compare incompatible build types: baseline={baseline.get('build_type')}, "
            f"current={current.get('build_type')} (both must be release)."
        )

    total_delta = int(current["apk_bytes"]) - int(baseline["apk_bytes"])
    category_deltas: dict[str, int] = {}
    warnings: list[str] = []

    if total_delta > warn_total_kib * 1024:
        warnings.append(
            f"Release APK total size grew by +{total_delta / 1024:.1f} KiB "
            f"(threshold +{warn_total_kib} KiB)."
        )

    for cat in CATEGORY_ORDER:
        cur_bytes = int(current.get("categories", {}).get(cat, {}).get("compressed_bytes", 0))
        base_bytes = int(baseline.get("categories", {}).get(cat, {}).get("compressed_bytes", 0))
        delta = cur_bytes - base_bytes
        category_deltas[cat] = delta
        if delta > warn_category_kib * 1024:
            warnings.append(
                f"Category `{cat}` grew by +{delta / 1024:.1f} KiB "
                f"(threshold +{warn_category_kib} KiB)."
            )

    return SizeComparison(
        total_delta_bytes=total_delta,
        category_deltas=category_deltas,
        warnings=warnings,
    )


def _fmt_bytes(num: int) -> str:
    return f"{num:,} B ({num / 1024:.1f} KiB)"


def _fmt_delta(num: int) -> str:
    sign = "+" if num > 0 else ""
    return f"{sign}{num:,} B ({sign}{num / 1024:.1f} KiB)"


def format_markdown(current: dict, baseline: dict | None = None, comparison: SizeComparison | None = None) -> str:
    lines = ["### Release APK Size Report", ""]
    lines.append(
        f"- **APK**: `{current['apk_name']}` — **{current['apk_bytes']:,} B "
        f"({current['apk_bytes'] / (1024 * 1024):.2f} MiB)**"
    )
    if baseline is not None and comparison is not None:
        base_label = baseline.get("label") or baseline.get("apk_name") or "baseline"
        lines.append(
            f"- **Baseline (`{base_label}`)**: {baseline['apk_bytes']:,} B "
            f"({baseline['apk_bytes'] / (1024 * 1024):.2f} MiB) | "
            f"**Delta**: **{_fmt_delta(comparison.total_delta_bytes)}**"
        )
    lines.append(f"- **SHA-256**: `{current['sha256']}`")
    lines.append("")

    if baseline is not None and comparison is not None:
        lines.append("| Category | Files | Baseline | Current | Delta | Uncompressed |")
        lines.append("|---|---:|---:|---:|---:|---:|")
        for cat in CATEGORY_ORDER:
            cur = current["categories"][cat]
            base = baseline.get("categories", {}).get(cat, {"compressed_bytes": 0})
            delta = comparison.category_deltas[cat]
            lines.append(
                f"| `{cat}` | {cur['count']} | {_fmt_bytes(base['compressed_bytes'])} | "
                f"{_fmt_bytes(cur['compressed_bytes'])} | {_fmt_delta(delta)} | "
                f"{_fmt_bytes(cur['uncompressed_bytes'])} |"
            )
    else:
        lines.append("| Category | Files | Compressed | Uncompressed |")
        lines.append("|---|---:|---:|---:|")
        for cat in CATEGORY_ORDER:
            cur = current["categories"][cat]
            lines.append(
                f"| `{cat}` | {cur['count']} | {_fmt_bytes(cur['compressed_bytes'])} | "
                f"{_fmt_bytes(cur['uncompressed_bytes'])} |"
            )

    if comparison and comparison.warnings:
        lines.append("")
        lines.append("#### Size Growth Warnings")
        for warning in comparison.warnings:
            lines.append(f"- {warning}")

    return "\n".join(lines) + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, help="Path to the Release APK file.")
    parser.add_argument("--baseline", type=Path, help="Optional Release baseline JSON to compare against.")
    parser.add_argument("--write-json", type=Path, help="Write structured size snapshot JSON to this path.")
    parser.add_argument("--label", default="", help="Optional label stored when writing JSON baseline.")
    parser.add_argument("--markdown-out", type=Path, help="Optional file to append/write Markdown report.")
    parser.add_argument("--warn-total-kib", type=int, default=DEFAULT_WARN_TOTAL_KIB)
    parser.add_argument("--warn-category-kib", type=int, default=DEFAULT_WARN_CATEGORY_KIB)
    parser.add_argument("--github-annotations", action="store_true", help="Emit ::warning:: lines for GitHub Actions.")
    parser.add_argument("--fail-on-warning", action="store_true", help="Exit non-zero when growth warnings trigger.")
    args = parser.parse_args(argv)

    current = analyze_apk(args.apk)
    if args.label:
        current["label"] = args.label

    baseline = None
    comparison = None
    if args.baseline is not None and args.baseline.is_file():
        baseline = json.loads(args.baseline.read_text(encoding="utf-8"))
        comparison = compare_reports(
            current,
            baseline,
            warn_total_kib=args.warn_total_kib,
            warn_category_kib=args.warn_category_kib,
        )

    markdown = format_markdown(current, baseline, comparison)
    sys.stdout.write(markdown)

    if args.github_annotations and comparison:
        for warning in comparison.warnings:
            print(f"::warning::{warning}")

    if args.markdown_out is not None:
        args.markdown_out.parent.mkdir(parents=True, exist_ok=True)
        args.markdown_out.write_text(markdown, encoding="utf-8")

    if args.write_json is not None:
        args.write_json.parent.mkdir(parents=True, exist_ok=True)
        args.write_json.write_text(
            json.dumps(current, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )

    if args.fail_on_warning and comparison and comparison.warnings:
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
