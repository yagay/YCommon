#!/usr/bin/env python3
"""Verify the complete built Maven distribution against a committed source revision."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys

root=Path(__file__).resolve().parent
checkout=root.parent
def git(*args):
    return subprocess.check_output(["git","-C",str(checkout),*args],text=True).strip()
dirty=git("status","--porcelain","--untracked-files=all")
if dirty:
    # Keep the strict committed-source gate; report actual conflicting paths.
    raise SystemExit("Sources or build definitions are modified:\n"+dirty[:12000])
metadata=json.loads((checkout/"common-version.json").read_text())
repo=root/"build/sdk-repository"
version=metadata["version"]
group=repo/"com/yagay/ycommon"
files={}
for artifact in metadata["sdkArtifacts"]+["common-gradle"]:
    base=group/artifact/version
    required=["pom"]+(["aar"] if artifact not in ("common-bom","common-gradle") else ["jar"] if artifact=="common-gradle" else [])
    for extension in required:
        path=base/f"{artifact}-{version}.{extension}"
        if not path.is_file():
            raise SystemExit(f"Missing SDK artifact: {path}")
    for path in sorted(base.glob("*")):
        if path.is_file():
            files[path.relative_to(repo).as_posix()]=hashlib.sha256(path.read_bytes()).hexdigest()
# Include generated Gradle plugin marker so plugin DSL provenance is recorded.
marker=repo/"com/yagay/ycommon/android/com.yagay.ycommon.android.gradle.plugin"/version
if not marker.is_dir():
    raise SystemExit("Missing Gradle plugin marker")
for path in sorted(marker.glob("*")):
    if path.is_file():files[path.relative_to(repo).as_posix()]=hashlib.sha256(path.read_bytes()).hexdigest()
actual={"commit":git("rev-parse","HEAD"),"version":version,"sha256":files}
manifest=root/"build/aar-manifest.json"
if sys.argv[1:]==["write"]:
    manifest.parent.mkdir(parents=True,exist_ok=True)
    manifest.write_text(json.dumps(actual,indent=2,sort_keys=True)+"\n")
elif sys.argv[1:]==["verify"]:
    if not manifest.is_file() or json.loads(manifest.read_text())!=actual:
        raise SystemExit("Maven manifest does not match checkout or artifact hashes")
else:
    raise SystemExit("Usage: aar_manifest.py write|verify")
print(f"Verified {len(files)} Maven files for {version} {actual['commit']}")
