"""Check local documentation and publish only the public website files. No network access."""
import argparse
from pathlib import Path
import posixpath
import re
import shutil
import subprocess
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
SITE = "sleepdown-site/"
PAGES = {".nojekyll", "index.html", "privacy.html", "styles.css", "app.js"}
LINK = re.compile(r"""\]\(\s*<?([^\s)>]+)>?|(?:src|srcset|href|poster)=["']([^"']+)["']""")
CSS_URL = re.compile(r"""url\(["']?([^)'" ]+)""")
JS_ASSET = re.compile(r"""["'](assets/[^"' \n]+)["']""")


def files_in_checkout() -> set[str]:
    paths = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=ROOT
    ).decode("utf-8").split("\0")
    return {p for p in paths if p and not p.lower().startswith("sleepdown-server/") and
            not (ROOT / p).is_symlink() and (ROOT / p).is_file()}


def public_asset(path: str) -> bool:
    return path in PAGES or (
        path.startswith("assets/") and
        (Path(path).suffix in {".ico", ".svg", ".png", ".webp", ".jpg", ".woff2"} or
         path == "assets/icons/LUCIDE-LICENSE.txt")
    )


def targets(text: str, source: str, website: bool):
    patterns = [LINK]
    if website:
        patterns.append(JS_ASSET if source.endswith(".js") else CSS_URL)
    else:
        text = re.sub(r"(?ms)^(?:~~~|```).*?^(?:~~~|```)[^\n]*", "", text)
    for pattern in patterns:
        for match in pattern.finditer(text):
            url = urlsplit(next(value for value in match.groups() if value))
            if url.scheme or url.netloc or not url.path:
                continue
            path = unquote(url.path)
            yield posixpath.normpath(posixpath.join(posixpath.dirname(source), path).lstrip("/"))


def check(root: Path, files: set[str]) -> tuple[set[str], list[str]]:
    errors = []
    site = {p[len(SITE):] for p in files if p.startswith(SITE) and public_asset(p[len(SITE):])}
    known = files | {parent.as_posix() for p in files for parent in Path(p).parents}
    linked = set()
    for path in sorted(files):
        if not path.endswith(".md"):
            continue
        body = (root / path).read_text(encoding="utf-8-sig")
        if path == "docs/AI_HANDOFF.md" and len(body.splitlines()) > 120:
            errors.append(f"{path} exceeds 120 lines")
        for target in targets(body, path, False):
            linked.add(target)
            if target not in known:
                errors.append(f"{path}: missing {target}")
    for path in sorted(files - linked):
        if path.startswith("docs/images/readme/"):
            errors.append(f"{path}: unused README image")
    for path in sorted(PAGES - site):
        errors.append(f"Missing website file: {path}")
    for path in sorted(site & PAGES):
        body = (root / SITE / path).read_text(encoding="utf-8")
        for target in targets(body, path, True):
            if target not in site:
                errors.append(f"{path}: missing or unpublished {target}")
    return site, errors


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pages-output", type=Path, help="Create a new directory for Pages")
    output = parser.parse_args().pages_output
    files = files_in_checkout()
    site, errors = check(ROOT, files)
    if errors:
        raise SystemExit("\n".join(errors))
    if output:
        output.mkdir()
        for path in sorted(site):
            dest = output / path
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / SITE / path, dest)
    size = sum((ROOT / path).stat().st_size for path in files)
    print(f"Checked documentation and {len(site)} public website files. "
          f"Working tree: {len(files)} files, {size / 1024**2:.2f} MiB excluding ignored files and Git history.")


if __name__ == "__main__":
    main()
