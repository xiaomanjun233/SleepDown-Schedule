"""Check PR or push changed paths without opening private files or using contributor text as code."""
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess


def android_change(path: str) -> bool:
    return path.startswith((
        "app/", "agent-runtime/", "schedule-domain/", "benchmark/",
        "coloros-wakeup-proxy/", "sleepdown-backdrop/", "third_party/", "gradle/",
        "buildSrc/", "build-logic/", ".github/scripts/",
    )) or path in {
        "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
        ".github/workflows/pr-checks.yml", "scripts/Invoke-AndroidBuild.ps1",
        "scripts/check_architecture.py", "scripts/check_localization.py",
    }


SOURCE_PATH = re.compile(
    r"(?:app|agent-runtime|schedule-domain|coloros-wakeup-proxy|sleepdown-backdrop)"
    r"/src/[^/]+/(?:java|kotlin)/.+\.(?:kt|java)"
)


def android_tasks(changed: list[str], *, pull_request: bool) -> tuple[bool, bool]:
    """Skip APK assembly only for PRs whose Android inputs are all ordinary source files."""
    inputs = [path for path in changed if android_change(path)]
    package = bool(inputs) and (not pull_request or any(not SOURCE_PATH.fullmatch(path) for path in inputs))
    return bool(inputs), package


def forbidden_path(path: str) -> bool:
    parts = PurePosixPath(path.lower()).parts
    return bool(parts) and (
        parts[0] in {"sleepdown-server", "sleepdown-promo", "tmp", "debug-artifacts", ".gradle-user-home", ".sleepdown-secrets", ".codex-attachments"}
        or any(part in {"build", ".gradle", ".kotlin"} for part in parts)
        or PurePosixPath(path.lower()).suffix in {".jks", ".keystore", ".apk", ".aab", ".db", ".sqlite", ".sqlite3"}
        or parts[-1] in {"local.properties", ".env", "ui.xml", "keystore.properties", "ai_handoff.md"}
        or parts[-1].endswith((".db-wal", ".db-shm", ".db-journal", ".apk.idsig", ".sleepdown"))
    )


def resolve_diff_range(event: dict) -> tuple[str | None, bool]:
    """Return (git_diff_range_or_None, force_android_checks)."""
    if "pull_request" in event:
        pull = event["pull_request"]
        base, head = pull["base"]["sha"], pull["head"]["sha"]
        if not all(re.fullmatch(r"[0-9a-f]{40,64}", sha) for sha in (base, head)):
            raise ValueError("Invalid PR commit identifiers")
        return f"{base}...{head}", False
    # Direct push to main: check changed paths when a valid range exists; force only on initial/missing range.
    before = event.get("before", "")
    after = event.get("after", "")
    if re.fullmatch(r"[0-9a-f]{40,64}", before) and re.fullmatch(r"[0-9a-f]{40,64}", after) and set(before) != {"0"}:
        return f"{before}..{after}", False
    return None, True


def main() -> None:
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8"))
    diff_range, force_android = resolve_diff_range(event)
    paths = subprocess.check_output(["git", "ls-files", "-z"]).decode("utf-8").split("\0")[:-1]
    if any(forbidden_path(path) for path in paths):
        raise SystemExit("Remove private data, credentials, local files or build outputs. See CONTRIBUTING.md.")
    run_android = package_debug = force_android
    if diff_range is not None:
        # Include deletions and both sides of moves, even when a source file moves into docs/.
        changed = subprocess.check_output(
            ["git", "diff", "--no-renames", "--name-only", "-z", diff_range]
        ).decode("utf-8").split("\0")
        run_android, package_debug = android_tasks(changed, pull_request="pull_request" in event)
        subprocess.run(["git", "diff", "--check", diff_range], check=True)
    with Path(os.environ["GITHUB_OUTPUT"]).open("a", encoding="utf-8") as output:
        output.write(f"android={str(run_android).lower()}\n")
        output.write(f"package_debug={str(package_debug).lower()}\n")
    print(f"Checked {len(paths)} paths (android={run_android}, package_debug={package_debug}).")


if __name__ == "__main__":
    main()
