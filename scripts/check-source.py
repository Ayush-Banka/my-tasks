#!/usr/bin/env python3
"""Formatting and safety checks that need no extra tools. Prints every problem and exits 1 if there are any."""
import pathlib
import re
import subprocess
import sys

root = pathlib.Path(__file__).resolve().parent.parent
listed = subprocess.run(["git", "ls-files", "-co", "--exclude-standard", "-z"], cwd=root, capture_output=True, text=True, check=True).stdout
files = [root / f for f in listed.split("\0") if f and (root / f).is_file()]
problems = []

BANNED = [
    (r"\b(println|print)\s*\(|android\.util\.Log|\bLog\.[vdiwe]\(|printStackTrace", "writes to the log, which could expose task text"),
    (r"\bTODO\b|\bFIXME\b", "unfinished work"),
    (r"@Suppress(Lint)?\b", "hides a warning"),
    (r"java\.net\.|HttpURLConnection|WebView", "network access"),
]
# The one place that may use the internet: it looks for updates of the app and fetches them. See docs/SECURITY.md.
NETWORK = "app/src/main/kotlin/app/tidytasks/updates/Download.kt"
# The design system: screens take every colour, size and text style from ui/theme.
DESIGN = [
    (r"\bColor\s*\(|\bColor\.(?!Transparent|Unspecified)[A-Z]", "its own colour; use MaterialTheme.colorScheme"),
    (r"\b\d+(\.\d+)?\.sp\b|\bfontSize\s*=", "its own text size; use MaterialTheme.typography"),
    (r"\b(?!0\.dp)\d+(\.\d+)?\.dp\b", "its own size; use Space, Radius, Size or TouchTarget"),
    (r"RoundedCornerShape\(\s*\d", "its own corner radius; use MaterialTheme.shapes or Radius"),
]
# One source of truth: screens read AppState and act through TaskStore, and never reach past it.
STATE = [
    (r"^import app\.tidytasks\.core\.data\.", "storage used directly; go through TaskStore"),
    (r"\b(MutableStateFlow|MutableSharedFlow|GlobalScope)\b", "a second store; keep shared state in TaskStore"),
    (r"mutableStateOf<?(List<Task>|Map<String, Task>|Task\b)", "a copy of stored tasks; keep the id and read AppState"),
]
SECRET = re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{35}|(?i:password|secret|api_?key)\s*[=:]\s*[\"'][^\"'$]{6,}")

for path in files:
    name = path.relative_to(root).as_posix()
    if path.suffix in {".jks", ".keystore", ".apk", ".aab"} or path.name == "signing.properties":
        problems.append(f"{name}: must not be in the project")
        continue
    if path.suffix not in {".kt", ".kts", ".xml", ".md", ".py", ".sh", ".toml", ".yml", ".properties"}:
        continue
    text = path.read_text(encoding="utf-8")
    if not text.endswith("\n"):
        problems.append(f"{name}: no newline at the end")
    for n, line in enumerate(text.split("\n"), 1):
        where = f"{name}:{n}"
        if line != line.rstrip():
            problems.append(f"{where}: trailing space")
        if SECRET.search(line):
            problems.append(f"{where}: looks like a secret")
        if path.suffix in {".kt", ".kts"}:
            if "\t" in line:
                problems.append(f"{where}: tab")
            if len(line) > 170:
                problems.append(f"{where}: {len(line)} characters, more than 170")
        if path.suffix == ".kt" and "/src/main/" in name:
            for pattern, why in BANNED:
                if re.search(pattern, line) and not (why == "network access" and name == NETWORK):
                    problems.append(f"{where}: {why}")
            if "/ui/" in name and re.search(r"^import (android\.|androidx\.activity|androidx\.sqlite)", line):
                problems.append(f"{where}: screens must not depend on Android or on storage")
            if "/ui/" in name:
                feature = "/ui/theme/" not in name and "/ui/components/" not in name
                for pattern, why in (DESIGN if feature else []) + STATE:
                    if re.search(pattern, line):
                        problems.append(f"{where}: {why}")
            if name.startswith("core/") and re.search(r"^import android(\.|x\.(?!sqlite))", line):
                problems.append(f"{where}: core must not depend on Android")

print("\n".join(problems) or f"Source checks passed ({len(files)} files).")
sys.exit(1 if problems else 0)
