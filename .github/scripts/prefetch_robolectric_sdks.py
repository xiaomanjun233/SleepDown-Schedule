#!/usr/bin/env python3
"""Prefetch Robolectric android-all-instrumented jars into the local Maven cache.

Robolectric 4.16.1 downloads these jars at test runtime from Maven Central, outside
Gradle's cache. If the jar already exists under ~/.m2/repository, MavenArtifactFetcher
skips the network. This script fills that cache before :ciCheck.
"""

from __future__ import annotations

import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
APP_TEST_ROOT = ROOT / "app" / "src" / "test"
APP_BUILD_FILE = ROOT / "app" / "build.gradle.kts"
ROBOLECTRIC_VERSION = "4.16.1"

# Robolectric 4.16.1 DefaultSdkProvider versions with preinstrumented i7 jars.
SDK_VERSIONS = {
    26: "8.0.0_r4-robolectric-r1-i7",
    28: "9-robolectric-4913185-2-i7",
    30: "11-robolectric-6757853-i7",
    31: "12-robolectric-7732740-i7",
    32: "12.1-robolectric-8229987-i7",
    33: "13-robolectric-9030017-i7",
    34: "14-robolectric-10818077-i7",
    35: "15-robolectric-13954326-i7",
}

MIRRORS = (
    "https://repo1.maven.org/maven2",
    "https://repo.maven.apache.org/maven2",
    "https://maven-central.storage-download.googleapis.com/maven2",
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


def download(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".tmp")
    request = urllib.request.Request(url, headers={"User-Agent": "SleepDown-CI"})
    with urllib.request.urlopen(request, timeout=120) as response, tmp.open("wb") as out:
        while True:
            chunk = response.read(1024 * 1024)
            if not chunk:
                break
            out.write(chunk)
    tmp.replace(dest)


def fetch_jar(version: str) -> None:
    dest = jar_destination(version)
    if dest.is_file() and dest.stat().st_size > 0:
        print(f"cached {dest}")
        return

    relative = (
        f"org/robolectric/android-all-instrumented/{version}/"
        f"android-all-instrumented-{version}.jar"
    )
    errors: list[str] = []
    for attempt in range(1, 5):
        for mirror in MIRRORS:
            url = f"{mirror}/{relative}"
            try:
                print(f"fetch {url} (attempt {attempt})")
                download(url, dest)
                if dest.is_file() and dest.stat().st_size > 0:
                    print(f"saved {dest} ({dest.stat().st_size} bytes)")
                    return
                errors.append(f"{url}: empty file")
            except urllib.error.HTTPError as error:
                errors.append(f"{url}: HTTP {error.code}")
                if error.code == 429:
                    time.sleep(min(30, 5 * attempt))
            except (urllib.error.URLError, TimeoutError, OSError) as error:
                errors.append(f"{url}: {error}")
        time.sleep(min(20, 3 * attempt))
    raise SystemExit("Failed to prefetch Robolectric SDK jar:\n" + "\n".join(errors[-12:]))


def main() -> None:
    version = declared_robolectric_version()
    if version != ROBOLECTRIC_VERSION:
        raise SystemExit(
            f"Prefetch table is for Robolectric {ROBOLECTRIC_VERSION}, found {version}"
        )
    for level in used_sdk_levels():
        fetch_jar(SDK_VERSIONS[level])


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(130)
