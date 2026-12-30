"""Enforce one-way dependencies between production layers and features."""

from collections import defaultdict
from dataclasses import dataclass
from pathlib import Path
import re
import sys


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.xiaomanjun.sleepdownschedule"
FORBIDDEN = {
    "core": {"app", "feature", "platform", "ui", "glass", "glow", "backdrop", "transition", "data"},
    "data": {"app", "feature", "platform", "ui", "glass", "glow", "backdrop", "transition"},
    "domain": {"app", "feature", "platform", "data", "core", "ui", "glass", "glow", "backdrop", "transition"},
    "model": {"app", "feature", "platform", "data", "core", "ui", "glass", "glow", "backdrop", "transition", "domain"},
    "platform": {"app", "feature", "glow", "glass", "backdrop"},
    "feature": {"app", "platform"},
    "ui": {"app", "feature", "platform", "data", "transition"},
    "backdrop": {"app", "feature", "platform", "data", "ui", "glass", "glow", "transition"},
    "glass": {"app", "feature", "platform", "data", "ui", "transition", "glow"},
    "glow": {"app", "feature", "platform", "data", "ui", "transition", "glass"},
    "transition": {"app", "feature", "platform", "data"},
}
LAYERS = set(FORBIDDEN) | {"app"}
# These types keep their published names in the root package with non-app layer ownership.
# All other root package Android entrypoints (Activities, Services, Receivers, WidgetProviders)
# are indexed automatically by declaration and owned by the "app" assembly layer.
ROOT_TYPES = {"CourseScheduleApp": "app", "AppDatabase": "data"}
MODIFIER_RE = (
    r"(?:(?:public|internal|protected|private|open|abstract|sealed|data|final|enum|"
    r"annotation|value|suspend|inline|const|lateinit|override|operator|infix|external|"
    r"tailrec|expect|actual|static)\s+)*"
)
TOP_LEVEL_TYPE_RE = re.compile(rf"(?m)^[ \t]*({MODIFIER_RE})(?:class|interface|object|record)\s+([A-Za-z_]\w*)")
TOP_LEVEL_FUN_RE = re.compile(
    rf"(?m)^[ \t]*({MODIFIER_RE})fun\s+(?:<[^()\n]*>\s*)?(?:[A-Za-z_][\w.<>?*,\s]*\.)?([A-Za-z_]\w*)\s*\("
)
TOP_LEVEL_PROP_RE = re.compile(
    rf"(?m)^[ \t]*({MODIFIER_RE})(?:val|var)\s+(?:<[^=:\n]*>\s*)?(?:[A-Za-z_][\w.<>?*,\s]*\.)?([A-Za-z_]\w*)\s*(?:[:=]|by\b)"
)
REFERENCE = re.compile(r"\b" + re.escape(PACKAGE) + r"\.([A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)")
ROOT_ALIAS = re.compile(r"\btypealias\s+(\w+)\s*=\s*" + re.escape(PACKAGE) + r"\.([\w.]+)")
ROOT_WILDCARD = re.compile(r"^import\s+" + re.escape(PACKAGE) + r"\.\*\s*;?\s*$", re.MULTILINE)
RAW_BACKDROP = r"(?:LayerBackdrop|rememberLayerBackdrop|drawBackdrop)"
BACKDROP_CALL = re.compile(r"\b" + RAW_BACKDROP + r"\s*[({]")
BACKDROP_ALIAS = re.compile(
    r"^\s*import\s+com\.sleepdown\.backdrop\.(?:backdrops\.)?" + RAW_BACKDROP + r"\s+as\s+(\w+)",
    re.MULTILINE,
)
DOMAIN_ANDROID_REF = re.compile(r"\b(?:android|androidx)\.[A-Za-z_]\w*")
COUI_REF = re.compile(r"\bcom\.itos\.coui\.[A-Za-z_]\w*")
SHARED_PREFS_CALL = re.compile(r"\bgetSharedPreferences\s*\(")


@dataclass(frozen=True)
class Dependency:
    path: str
    line: int
    source: str
    target: str

    @property
    def location(self) -> str:
        return f"{self.path}:{self.line}: {self.source} -> {self.target}"


def code_only(source: str) -> str:
    """Mask literals and nested comments, preserving offsets and line numbers."""
    result = list(source)
    index = 0
    while index < len(source):
        start = index
        if source.startswith("//", index):
            index = source.find("\n", index)
            if index < 0:
                index = len(source)
        elif source.startswith("/*", index):
            depth = 1
            index += 2
            while index < len(source) and depth:
                if source.startswith("/*", index):
                    depth += 1
                    index += 2
                elif source.startswith("*/", index):
                    depth -= 1
                    index += 2
                else:
                    index += 1
        elif source.startswith('"""', index):
            end = source.find('"""', index + 3)
            index = len(source) if end < 0 else end + 3
        elif source[index] in {'"', "'"}:
            quote = source[index]
            index += 1
            while index < len(source):
                if source[index] == "\\":
                    index += 2
                elif source[index] == quote:
                    index += 1
                    break
                else:
                    index += 1
        else:
            index += 1
            continue
        for position in range(start, min(index, len(source))):
            if result[position] != "\n":
                result[position] = " "
    return "".join(result)


def node(parts: list[str]) -> str | None:
    if not parts or parts[0] not in LAYERS:
        return None
    return ".".join(parts[:2]) if parts[0] == "feature" and len(parts) > 1 else parts[0]


def package_edge(source: str, reference: str, packages: set[str]) -> tuple[str, str] | None:
    """Compare the first diverging siblings. A class, function or property is not a subpackage."""
    target = reference
    while target and target not in packages:
        target = target.rpartition(".")[0]
    if not source or not target or target == source:
        return None
    left, right = source.split("."), target.split(".")
    for level, (a, b) in enumerate(zip(left, right)):
        if a != b:
            return ".".join(left[:level + 1]), ".".join(right[:level + 1])
    # Hosts such as app.ui deliberately supply shared types to their children. Import adapters
    # instead consume independent contracts and must never depend on the importing host.
    if "feature.importing" in (source, target):
        return ".".join(left[:3]), ".".join(right[:3])
    return None


def top_level_declarations(source: str) -> set[str]:
    """Extract non-private top-level class, object, interface, function, and property names."""
    flat = []
    brace_depth = 0
    paren_depth = 0
    for ch in source:
        if ch == "{":
            brace_depth += 1
            flat.append(" ")
        elif ch == "}":
            brace_depth = max(0, brace_depth - 1)
            flat.append("\n")
        elif brace_depth == 0:
            if ch == "(":
                paren_depth += 1
                flat.append("(")
            elif ch == ")":
                paren_depth = max(0, paren_depth - 1)
                flat.append(")")
            elif paren_depth == 0:
                flat.append(ch)
            else:
                flat.append(" ")
        else:
            flat.append("\n" if ch == "\n" else " ")
    text = "".join(flat)
    names = set()
    for pattern in (TOP_LEVEL_TYPE_RE, TOP_LEVEL_FUN_RE, TOP_LEVEL_PROP_RE):
        for match in pattern.finditer(text):
            modifiers = match[1].split()
            if "private" not in modifiers:
                names.add(match[2])
    return names


def scan(root: Path) -> tuple[list[Dependency], int]:
    dependencies = []
    units = []
    packages = set()
    aliases = defaultdict(set)
    root_symbols = defaultdict(set)
    source_sets = (path for module in ("app", "agent-runtime", "schedule-domain") for path in (root / module / "src").glob("*"))
    for source_set in sorted(source_sets):
        if source_set.name.lower().startswith(("test", "androidtest")):
            continue
        for language in ("java", "kotlin"):
            package_root = source_set / language / PACKAGE.replace(".", "/")
            for path in sorted(package_root.rglob("*")):
                if path.suffix not in {".kt", ".java"}:
                    continue
                parts = path.relative_to(package_root).parts
                # Stable root Android entrypoints participate as application assembly.
                folders = list(parts[:-1])
                owner = node(folders) or ROOT_TYPES.get(path.stem, "app")
                source = code_only(path.read_text(encoding="utf-8"))
                package = ".".join(folders)
                packages.add(package)
                units.append((path.relative_to(root).as_posix(), owner, package, source))
                if len(parts) == 1:
                    file_aliases = set()
                    for match in ROOT_ALIAS.finditer(source):
                        aliases[match[1]].add(match[2])
                        file_aliases.add(match[1])
                    declarations = top_level_declarations(source)
                    if declarations:
                        for decl in declarations:
                            if decl not in file_aliases:
                                root_symbols[decl].add(owner)
                    elif not file_aliases:
                        root_symbols[path.stem].add(owner)

    def resolve(reference: str, visited: frozenset[str] = frozenset()) -> set[str]:
        if node(reference.split(".")):
            return {reference}
        alias = reference.split(".")[0]
        if alias in ROOT_TYPES:
            return {ROOT_TYPES[alias]}
        if alias in aliases:
            if alias in visited:
                return set()
            return {target for value in aliases.get(alias, ())
                for target in resolve(value, visited | {alias})}
        if alias in root_symbols:
            return set(root_symbols[alias])
        return set()

    for path, owner, package, source in units:
        # Hosts may pass a LayerBackdrop as a value. Rendering and sampling layers own creation and drawing.
        if owner not in {"glass", "backdrop"}:
            raw = BACKDROP_CALL.search(source)
            if not raw:
                for alias in BACKDROP_ALIAS.finditer(source):
                    raw = re.search(r"\b" + re.escape(alias[1]) + r"\s*[({]", source)
                    if raw:
                        break
            if raw:
                dependencies.append(Dependency(path, source.count("\n", 0, raw.start()) + 1,
                                               owner, "sleepdown.backdrop"))
        if owner == "domain":
            android_ref = DOMAIN_ANDROID_REF.search(source)
            if android_ref:
                dependencies.append(Dependency(path, source.count("\n", 0, android_ref.start()) + 1,
                                               owner, "android.platform"))
        if owner == "core":
            coui_ref = COUI_REF.search(source)
            if coui_ref:
                dependencies.append(Dependency(path, source.count("\n", 0, coui_ref.start()) + 1,
                                               owner, "coui.kit"))
        if owner in {"glow", "glass"}:
            prefs_ref = SHARED_PREFS_CALL.search(source)
            if prefs_ref:
                dependencies.append(Dependency(path, source.count("\n", 0, prefs_ref.start()) + 1,
                                               owner, "android.preferences"))
        references = [(match[1], match.start()) for match in REFERENCE.finditer(source)]
        if ROOT_WILDCARD.search(source) or package == "":
            references.extend((match[0], match.start()) for match in re.finditer(r"\b\w+\b", source)
                if match[0] in aliases or match[0] in ROOT_TYPES or match[0] in root_symbols)
        for reference, offset in references:
            for resolved in resolve(reference):
                target = node(resolved.split("."))
                if target != owner:
                    dependencies.append(Dependency(path, source.count("\n", 0, offset) + 1, owner, target))
                else:
                    edge = package_edge(package, resolved, packages)
                    if edge:
                        dependencies.append(Dependency(path, source.count("\n", 0, offset) + 1, *edge))
    return dependencies, len(units)


def forbidden(edge: Dependency) -> bool:
    if edge.target in {"sleepdown.backdrop", "android.platform", "coui.kit", "android.preferences"}:
        return True
    if edge.source == "feature.ai" and edge.target.startswith("feature."):
        return True
    if (edge.source, edge.target) in {
        ("feature.agent", "feature.importing"), ("feature.importing", "feature.agent")
    }:
        return True
    return edge.target.split(".")[0] in FORBIDDEN.get(edge.source.split(".")[0], set())


def forbidden_dependencies(dependencies: list[Dependency]) -> set[tuple[str, str]]:
    return {(item.path, item.target) for item in dependencies if forbidden(item)}


def cyclic_edges(dependencies: list[Dependency]) -> set[tuple[str, str]]:
    graph = defaultdict(set)
    for item in dependencies:
        graph[item.source].add(item.target)

    def reaches(start: str, end: str) -> bool:
        pending = [start]
        visited = set()
        while pending:
            current = pending.pop()
            if current == end:
                return True
            if current not in visited:
                visited.add(current)
                pending.extend(graph.get(current, ()))
        return False

    return {(source, target) for source in graph for target in graph[source] if reaches(target, source)}


def assess(dependencies: list[Dependency]) -> list[str]:
    errors = []
    for path, target in sorted(forbidden_dependencies(dependencies)):
        item = next(item for item in dependencies if item.path == path and item.target == target)
        errors.append(f"Forbidden dependency: {item.location}")
    for source, target in sorted(cyclic_edges(dependencies)):
        item = next(item for item in dependencies if item.source == source and item.target == target)
        errors.append(f"Dependency cycle: {item.location}")
    return errors


def main() -> int:
    dependencies, checked = scan(ROOT)
    errors = assess(dependencies)
    if errors:
        print("Architecture check failed:\n" + "\n".join(errors), file=sys.stderr)
        return 1
    print(f"Architecture boundaries passed ({checked} production Kotlin/Java files, "
          "0 forbidden dependencies, 0 cycle edges).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
