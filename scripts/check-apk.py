#!/usr/bin/env python3
"""Checks the built release app: only the permissions we chose, not debuggable, no unexpected entry points, and a valid signature if signed."""
import os
import pathlib
import re
import subprocess
import sys

root = pathlib.Path(__file__).resolve().parent.parent
apks = sorted((root / "app/build/outputs/apk/release").glob("*.apk"))
if len(apks) != 1:
    sys.exit(f"Expected one release app file, found {len(apks)}")
apk = apks[0]
tools = sorted((pathlib.Path(os.environ["ANDROID_HOME"]) / "build-tools").iterdir())[-1]
badging = subprocess.run([tools / "aapt2", "dump", "badging", apk], capture_output=True, text=True, check=True).stdout
manifest = subprocess.run([tools / "aapt2", "dump", "xmltree", "--file", "AndroidManifest.xml", apk], capture_output=True, text=True, check=True).stdout
problems = []
# docs/SECURITY.md says what each one is for. The last is added by AndroidX for itself and grants no access to anything.
PERMISSIONS = {f"android.permission.{name}" for name in (
    "POST_NOTIFICATIONS", "USE_EXACT_ALARM", "SCHEDULE_EXACT_ALARM", "RECEIVE_BOOT_COMPLETED", "USE_FULL_SCREEN_INTENT", "INTERNET", "REQUEST_INSTALL_PACKAGES",
)} | {"app.tidytasks.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
asked = set(re.findall(r"^uses-permission[^:]*: name='([^']+)'", badging, re.M))
if asked != PERMISSIONS:
    problems.append(f"permissions are not the expected ones: {sorted(asked ^ PERMISSIONS)}")
if "application-debuggable" in badging:
    problems.append("is debuggable")
# What other apps can start: the launcher screen, and an AndroidX receiver that only the system and adb may call.
EXPECTED = {("app.tidytasks.MainActivity", None), ("androidx.profileinstaller.ProfileInstallReceiver", "android.permission.DUMP")}
exported = set()
for part in re.split(r"\n\s*E: ", manifest):
    if part.split(" ", 1)[0] not in {"activity", "activity-alias", "receiver", "service", "provider"}:
        continue
    value = {key: found.group(1) for key in ("name", "permission", "exported") if (found := re.search(rf":{key}\(0x\w+\)=\"?([^\s\"]+)", part))}
    if value.get("exported") == "true":
        exported.add((value.get("name"), value.get("permission")))
if exported != EXPECTED:
    problems.append(f"entry points are not the expected ones: {sorted(exported ^ EXPECTED, key=str)}")
print(f"{apk.name}: {apk.stat().st_size / 1e6:.1f} MB, entry points: {', '.join(sorted(name.rsplit('.', 1)[1] for name, _ in exported))}")
if apk.name.endswith("-unsigned.apk"):
    print("Not signed. Run scripts/create-signing-key.sh to be able to install it.")
else:
    subprocess.run([tools / "apksigner", "verify", "--min-sdk-version", "29", apk], check=True)
    print("Signature is valid.")
if problems:
    sys.exit("\n".join(problems))
