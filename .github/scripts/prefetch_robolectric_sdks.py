#!/usr/bin/env python3
"""Prefetch Robolectric android-all-instrumented jars into the local Maven cache.

Robolectric 4.16.1 downloads these jars at test runtime from Maven Central, outside
Gradle's cache. If the jar already exists under ~/.m2/repository, MavenArtifactFetcher
skips the network. This script fills that cache before :ciCheck.
"""

from __future__ import annotations

import hashlib
import os
import re
import shutil
import sys
import time
import urllib.request
from http.client import HTTPException
from pathlib import Path
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[2]
APP_TEST_ROOT = ROOT / "app" / "src" / "test"
APP_BUILD_FILE = ROOT / "app" / "build.gradle.kts"
ROBOLECTRIC_VERSION = "4.16.1"

# Robolectric 4.16.1 DefaultSdkProvider version and Maven Central .jar.sha256 for each API level.
SDK_VERSIONS = {
    26: ("8.0.0_r4-robolectric-r1-i7", "712196356bf61fbcb186f41135c33e6d3416be31543d7be120a33bc898cc1208"),
    28: ("9-robolectric-4913185-2-i7", "dbb1c88987b54cef3132695a1b4d2f4851ba06286a6fa7d15772f98fd1f0cdf7"),
    30: ("11-robolectric-6757853-i7", "7f4accae465a47e75e7591877b98e71fb982a908cffc4ba4b3ca0319cb6a0a10"),
    31: ("12-robolectric-7732740-i7", "ee2dbe28bfe63ddce34a2d631c6168c131f78a4cb58caeb4d832988e936760cb"),
    32: ("12.1-robolectric-8229987-i7", "4bcf8fde62de31d0c6d6b98bd667abc9da526d46848d31284b5238ca6192c3ca"),
    33: ("13-robolectric-9030017-i7", "1c3fd182c03d47626686ca3b39c4ec5bdb0898b1056f4eb8f96f32c6209a5c04"),
    34: ("14-robolectric-10818077-i7", "3fdac2d463f431c6b8d83b9d0ca739e795de75fffedee648c6761bd4bd864701"),
    35: ("15-robolectric-13954326-i7", "06c4c8602d6db7486266a982bc55834ed6dfebd62a0b88daca204139ecf142cb"),
}

MIRRORS = (
    "https://maven-central.storage-download.googleapis.com/maven2",
    "https://repo.maven.apache.org/maven2",
    "https://repo1.maven.org/maven2",
)

SDK_PATTERN = re.compile(r"sdk\s*=\s*\[([^\]]+)\]")
ROBOLECTRIC_PATTERN = re.compile(r'org\.robolectric:robolectric:([^"]+)')


def local_maven_repo() -> Path:
    override = os.environ.get("MAVEN_REPO_LOCAL")
    if override:
        return Path(override)
    return Path.home() / ".m2" / "repository"


def declared_robolectric_version() -> str:
    match = ROBOLECTRIC_PATTERN.search(APP_BUILD_FILE.read_text(encoding="utf-8"))
    if match is None:
        raise SystemExit(f"Could not find Robolectric version in {APP_BUILD_FILE}")
    return match.group(1)


def used_sdk_levels() -> list[int]:
    levels: set[int] = set()
    for path in APP_TEST_ROOT.rglob("*Test.kt"):
        for match in SDK_PATTERN.finditer(path.read_text(encoding="utf-8")):
            for part in match.group(1).split(","):
                token = part.strip()
                if token.isdigit():
                    levels.add(int(token))
    if not levels:
        raise SystemExit("No Robolectric sdk levels found in app unit tests")
    unknown = sorted(level for level in levels if level not in SDK_VERSIONS)
    if unknown:
        raise SystemExit(
            "Update SDK_VERSIONS for Robolectric "
            f"{ROBOLECTRIC_VERSION}; missing API levels: {unknown}"
        )
    return sorted(levels)


def jar_destination(version: str) -> Path:
    return (
        local_maven_repo()
        / "org"
        / "robolectric"
        / "android-all-instrumented"
        / version
        / f"android-all-instrumented-{version}.jar"
    )


def matches_checksum(path: Path, expected: str) -> bool:
    if not path.is_file():
        return False
    digest = hashlib.sha256()
    with path.open("rb") as jar:
        for chunk in iter(lambda: jar.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest() == expected


def download(url: str, dest: Path, expected: str) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "SleepDown-CI"})
    with TemporaryDirectory(dir=dest.parent) as temp:
        tmp = Path(temp) / dest.name
        with urllib.request.urlopen(request, timeout=60) as response, tmp.open("wb") as out:
            shutil.copyfileobj(response, out, length=1024 * 1024)
        if not matches_checksum(tmp, expected):
            raise OSError("SHA-256 mismatch")
        tmp.replace(dest)


def fetch_jar(version: str, expected: str) -> None:
    dest = jar_destination(version)
    if matches_checksum(dest, expected):
        print(f"cached {dest}")
        return
    if dest.exists():
        print(f"Invalid cached SDK {version}, fetching a verified copy")

    relative = f"org/robolectric/android-all-instrumented/{version}/{dest.name}"
    for attempt in range(1, 4):
        if attempt > 1:
            time.sleep(5 * (attempt - 1))
        for mirror in MIRRORS:
            url = f"{mirror}/{relative}"
            try:
                print(f"fetch {url} (attempt {attempt})")
                download(url, dest, expected)
            except (OSError, HTTPException) as error:
                # Try the next origin immediately, including on HTTP 429 or a truncated transfer.
                print(f"{mirror} failed for {version}: {error}", file=sys.stderr)
                continue
            print(f"saved {dest} ({dest.stat().st_size} bytes)")
            return
    raise SystemExit(f"Failed to prefetch verified Robolectric SDK {version}")


def main() -> None:
    version = declared_robolectric_version()
    if version != ROBOLECTRIC_VERSION:
        raise SystemExit(
            f"Prefetch table is for Robolectric {ROBOLECTRIC_VERSION}, found {version}"
        )
    for level in used_sdk_levels():
        fetch_jar(*SDK_VERSIONS[level])


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(130)
