#!/usr/bin/env python3
"""Checks that everything `core` calls really exists on a phone running the oldest supported Android.

`core` is compiled as plain Java code, so the compiler and Android lint cannot tell when it uses a Java method
that Android lacks, or a library class that only exists in the computer version of that library.
"""
import functools
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

root = pathlib.Path(__file__).resolve().parent.parent
MIN_SDK = int(re.search(r"minSdk = (\d+)", (root / "app/build.gradle.kts").read_text()).group(1))
COMPILE_SDK = re.search(r"compileSdk = (\d+)", (root / "app/build.gradle.kts").read_text()).group(1)
javap = pathlib.Path(os.environ["JAVA_HOME"]) / "bin/javap"
versions = dict(re.findall(r'^(\w+) = "([^"]+)"', (root / "gradle/libs.versions.toml").read_text(), re.M))
cache = pathlib.Path(os.environ["GRADLE_USER_HOME"]) / "caches/modules-2/files-2.1"

classes = sorted((root / "core/build/classes/kotlin/main").rglob("*.class"))
if not classes:
    sys.exit("Build core first")
code = subprocess.run([javap, "-p", "-c", *classes], capture_output=True, text=True, check=True).stdout
calls = sorted(set(re.findall(r"// (?:Interface)?(?:Method|Field) ((?:java|androidx/sqlite)/[^ \n]+)", code)))

# Android's own classes, with the version each one and each of its members first appeared in.
android = {}
for c in ET.parse(pathlib.Path(os.environ["ANDROID_HOME"]) / f"platforms/android-{COMPILE_SDK}/data/api-versions.xml").getroot().iter("class"):
    first = int(c.get("since", 1))
    members = {m.get("name"): int(m.get("since", first)) for m in c if m.tag in ("method", "field")}
    parents = [(m.get("name"), int(m.get("since", first))) for m in c if m.tag in ("extends", "implements")]
    android[c.get("name")] = (first, members, parents)


def since(owner, member):
    """The Android version that first had this member, or None if none does."""
    if owner not in android:
        return None
    first, members, parents = android[owner]
    found = [max(first, members[member])] if member in members else []
    found += [max(first, at, s) for parent, at in parents if (s := since(parent, member)) is not None]
    return min(found, default=None)


with tempfile.TemporaryDirectory() as folder:
    jars = []
    for aar in cache.glob(f"androidx.sqlite/sqlite-android/{versions['sqlite']}/*/*.aar"):
        jar = pathlib.Path(folder) / "sqlite.jar"
        jar.write_bytes(zipfile.ZipFile(aar).read("classes.jar"))
        jars.append(str(jar))
    if not jars:
        sys.exit("The Android version of androidx.sqlite is not downloaded yet; build the app first")

    @functools.cache
    def library(owner):
        shown = subprocess.run([javap, "-p", "-s", "-cp", jars[0], owner.replace("/", ".")], capture_output=True, text=True)
        return shown.stdout if shown.returncode == 0 else ""

    problems = []
    for call in calls:
        owner_and_name, descriptor = call.split(":", 1)
        owner, name = owner_and_name.rsplit(".", 1)
        name = name.strip('"')
        if owner.startswith("java/"):
            first = since(owner, name + descriptor if descriptor.startswith("(") else name)
            if first is None or first > MIN_SDK:
                problems.append(f"{call}: " + ("not on Android" if first is None else f"needs Android API {first}, the app supports {MIN_SDK}"))
        else:
            lines = library(owner).split("\n")
            if not any(f"descriptor: {descriptor}" in line and re.search(rf"[ .]{re.escape(name)}[(;]", lines[i - 1]) for i, line in enumerate(lines)):
                problems.append(f"{call}: not in the Android version of the library")

print("\n".join(problems) or f"All {len(calls)} Java and SQLite calls exist on Android API {MIN_SDK}.")
sys.exit(1 if problems else 0)
