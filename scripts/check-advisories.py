#!/usr/bin/env python3
"""Looks up every locked library in the public OSV vulnerability database (https://osv.dev).

Needs internet. Sends only library names and versions. Exits 1 if a library that ships in the app has a known
advisory; advisories in build and test tools are listed but do not fail the check.
"""
import json
import pathlib
import sys
import urllib.request

root = pathlib.Path(__file__).resolve().parent.parent
found = {}
for lock in sorted(root.glob("*/gradle.lockfile")):
    for line in lock.read_text().splitlines():
        if line.startswith("#") or line.startswith("empty=") or "=" not in line:
            continue
        coordinate, configurations = line.split("=", 1)
        shipped = lock.parent.name == "app" and "releaseRuntimeClasspath" in configurations.split(",")
        found[coordinate] = found.get(coordinate, False) or shipped

names = sorted(found)
bad = 0
for start in range(0, len(names), 500):
    part = names[start:start + 500]
    queries = [{"package": {"ecosystem": "Maven", "name": c.rsplit(":", 1)[0]}, "version": c.rsplit(":", 1)[1]} for c in part]
    request = urllib.request.Request("https://api.osv.dev/v1/querybatch", json.dumps({"queries": queries}).encode(), {"Content-Type": "application/json"})
    for coordinate, result in zip(part, json.load(urllib.request.urlopen(request, timeout=60))["results"]):
        for advisory in result.get("vulns", []):
            print(f"{'SHIPPED ' if found[coordinate] else 'tooling '} {coordinate}  https://osv.dev/{advisory['id']}")
            bad += found[coordinate]
print(f"Checked {len(names)} libraries, {sum(found.values())} of them shipped in the app. Advisories affecting the app: {bad}.")
sys.exit(1 if bad else 0)
