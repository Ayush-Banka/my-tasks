#!/usr/bin/env python3
"""Prints how many tests ran and, where measured, how much of the code they covered."""
import pathlib
import sys
import xml.etree.ElementTree as ET

module = pathlib.Path(__file__).resolve().parent.parent / sys.argv[1] / "build"
totals = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
for file in (module / "test-results/test").glob("*.xml"):
    suite = ET.parse(file).getroot()
    for key in totals:
        totals[key] += int(suite.get(key, 0))
print(", ".join(f"{value} {key}" for key, value in totals.items()))
report = module / "reports/jacoco/test/jacocoTestReport.xml"
if report.exists():
    for counter in ET.fromstring(report.read_text().split("?>", 1)[1].split("]>")[-1].split('dtd">')[-1]).findall("counter"):
        if counter.get("type") in {"LINE", "BRANCH"}:
            covered, missed = int(counter.get("covered")), int(counter.get("missed"))
            print(f"{counter.get('type').lower()} coverage {100 * covered / (covered + missed):.1f}% ({covered} of {covered + missed})")
if totals["tests"] == 0:
    sys.exit("No tests ran")
