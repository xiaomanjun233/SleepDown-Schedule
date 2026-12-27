"""Emit only JUnit counts, without test inputs, stack traces or captured logs."""
from pathlib import Path
import xml.etree.ElementTree as ET

SUITES = {
    "agent-runtime": "test",
    "schedule-domain": "test",
    "sleepdown-backdrop": "testAndroidHostTest",
    "coloros-wakeup-proxy": "testDebugUnitTest",
    "app": "testDebugUnitTest",
}


def summarize(root: Path) -> bool:
    print("### JVM tests\n\n| Module | Passed | Failed | Skipped |\n|---|---:|---:|---:|")
    success = True
    migrations_ran = False
    failures: list[str] = []
    for module, task in SUITES.items():
        passed = failed = skipped = 0
        for path in (root / module / "build/test-results" / task).glob("TEST-*.xml"):
            suite = ET.parse(path).getroot()
            for case in suite.iter("testcase"):
                if case.find("skipped") is not None:
                    skipped += 1
                elif case.find("failure") is not None or case.find("error") is not None:
                    failed += 1
                    if len(failures) < 20:
                        cls = case.get("classname", "?")
                        name = case.get("name", "?")
                        failures.append(f"- `{module}`: `{cls} > {name}`")
                else:
                    passed += 1
                    if module == "app" and case.get("classname", "").endswith(".DatabaseMigrationExecutionTest"):
                        migrations_ran = True
        print(f"| {module} | {passed} | {failed} | {skipped} |")
        if failed or not passed:
            success = False
    if failures:
        print("\n#### Failed test cases\n")
        for line in failures:
            print(line)
    if not migrations_ran:
        print("\nNo passing SQLite migration tests were reported.")
    return success and migrations_ran


if __name__ == "__main__":
    raise SystemExit(0 if summarize(Path.cwd()) else 1)
