#!/usr/bin/env python3
"""Puts the two files of an update into release/<version>/: the app, and the small file that tells phones about it.

Usage, after scripts/verify.sh:   . scripts/env.sh; python3 scripts/prepare-update.py "What is new, in one line"
Uploads nothing.
"""
import hashlib
import os
import pathlib
import re
import shutil
import subprocess
import sys

if len(sys.argv) != 2 or "\n" in sys.argv[1]:
    sys.exit(__doc__)
root = pathlib.Path(__file__).resolve().parent.parent
apk = root / "app/build/outputs/apk/release/app-release.apk"
if not apk.exists():
    sys.exit("Build the signed release app first: scripts/verify.sh")
tools = sorted((pathlib.Path(os.environ["ANDROID_HOME"]) / "build-tools").iterdir())[-1]
subprocess.run([tools / "apksigner", "verify", "--min-sdk-version", "29", apk], check=True)
badging = subprocess.run([tools / "aapt2", "dump", "badging", apk], capture_output=True, text=True, check=True).stdout
code, name = re.search(r"versionCode='(\d+)' versionName='([^']+)'", badging).groups()
folder = root / "release" / name
folder.mkdir(parents=True, exist_ok=True)
target = folder / f"my-tasks-{name}.apk"
shutil.copyfile(apk, target)
# The app reads this file as the newest version, so it must describe exactly the file next to it.
info = {
    "versionCode": code, "versionName": name, "size": target.stat().st_size, "sha256": hashlib.sha256(target.read_bytes()).hexdigest(), "notes": sys.argv[1],
}
(folder / "my-tasks.properties").write_text("".join(f"{key}={value}\n" for key, value in info.items()), encoding="utf-8")
print(f"{folder.relative_to(root)}: {', '.join(sorted(f.name for f in folder.iterdir()))}")
