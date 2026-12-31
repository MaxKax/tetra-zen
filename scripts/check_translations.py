#!/usr/bin/env python3
"""Reports missing, unused and mismatched translations."""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))


def read(path):
    """name -> (text, translatable)"""
    strings = ET.parse(path).getroot().iter("string")
    return {s.get("name"): (s.text or "", s.get("translatable") != "false") for s in strings}


def placeholders(text):
    return sorted(re.findall(r"%\d\$[sd]", text))


errors = []
english = read("app/res/values/strings.xml")

code = ""
for path in glob.glob("app/src/**/*.java", recursive=True) + ["app/AndroidManifest.xml"]:
    with open(path, encoding="utf-8") as f:
        code += f.read()
for name in english:
    if not re.search(rf"(R\.string\.|@string/){name}\b", code):
        errors.append(f"unused: {name}")

for path in sorted(glob.glob("app/res/values-*/strings.xml")):
    other = read(path)
    for name, (text, translatable) in english.items():
        if name not in other:
            if translatable:
                errors.append(f"{path}: {name} is missing")
        elif placeholders(other[name][0]) != placeholders(text):
            errors.append(f"{path}: placeholders of {name} differ")
    errors += [f"{path}: {name} doesn't exist in English" for name in other if name not in english]
    # The app breaks this line at the comma.
    if ", " not in other["new_round_hint"][0]:
        errors.append(f"{path}: new_round_hint needs a comma")

print("\n".join(errors) or "Translations are complete")
sys.exit(bool(errors))
