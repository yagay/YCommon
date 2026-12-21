#!/usr/bin/env python3
"""Record and verify locally built AARs against this checkout; not a signed release."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys

root=Path(__file__).resolve().parent
checkout=root.parent
def git(*args):
    return subprocess.check_output(["git","-C",str(checkout),*args],text=True).strip()
if git("status","--porcelain","--untracked-files=all","--","common-ui/src","common-hook/src","common-build/ui/build.gradle","common-build/hook/build.gradle","common-build/settings.gradle","common-build/build.gradle","common-build/gradle.properties","gradle/wrapper","common-version.json"):
    raise SystemExit("Common sources or build definitions are modified")
metadata=json.loads((checkout/"common-version.json").read_text())
files={m:root/m/"build/outputs/aar"/(m+"-release.aar") for m in ("ui","hook")}
try:
    actual={"commit":git("rev-parse","HEAD"),"version":metadata["version"],
            "sha256":{m:hashlib.sha256(p.read_bytes()).hexdigest() for m,p in files.items()}}
except FileNotFoundError:
    raise SystemExit("Build both common AARs before selecting AAR mode")
manifest=root/"build/aar-manifest.json"
if sys.argv[1:]==["write"]:
    manifest.parent.mkdir(parents=True,exist_ok=True)
    manifest.write_text(json.dumps(actual,indent=2)+"\n")
elif sys.argv[1:]==["verify"]:
    if not manifest.is_file() or json.loads(manifest.read_text())!=actual:
        raise SystemExit("Common AAR manifest does not match checkout or AAR hashes; rebuild")
else:
    raise SystemExit("Usage: aar_manifest.py write|verify")
print("Verified local common AARs "+actual["version"]+" "+actual["commit"])
