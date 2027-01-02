#!/usr/bin/env python3
"""Enforce concrete host boundaries; names and domain labels are not a ban list."""
import json
import re
from pathlib import Path
root=Path(__file__).resolve().parent.parent
config=json.loads((root/"tests/domain-boundary.json").read_text())
pack=json.loads((root/"common-media/manifest.json").read_text())
base_dirs=("common-hook/src/main","common-ui/src/main")
all_dirs=base_dirs+("common-media/src/main","common-media/src/android","common-services/src/main","common-core/src/main","common-core/src/android","common-services/src/android","common-androidx/src/main","common-compose/src/main","common-web/src/main","common-hook-modern/src/main","common-dexkit/src/main","common-files/src/main","common-files/src/android","common-sync/src/main","common-sync/src/android","common-security/src/main","common-security/src/android","common-package/src/main","common-package/src/android")
errors=[]
optional={p.relative_to(root).as_posix() for p in (root/"common-media/src/main").rglob("*") if p.suffix in (".kt",".java")}
if optional!=set(pack["files"]):
    errors.append("Optional media source inventory differs: "+str(sorted(optional^set(pack["files"]))))
services=json.loads((root/"common-services/manifest.json").read_text())
service_files={p.relative_to(root).as_posix() for p in (root/"common-services/src/main").rglob("*") if p.suffix in (".kt",".java")}
if service_files!=set(services["files"]):errors.append("Optional service source inventory differs")
# Detect duplicate compiled types across the base and optional pack by package+file name
# (these source files use one stable primary type per file).
seen={}
for directory in all_dirs:
    for path in (root/directory).rglob("*"):
        if path.suffix not in (".kt",".java"):continue
        source=path.read_text(encoding="utf-8")
        package=re.search(r"^\s*package\s+([\w.]+)",source,re.M)
        if package:
            key=package.group(1)+"."+path.stem
            if key in seen:errors.append("Duplicate source identity: "+key)
            seen[key]=path.relative_to(root).as_posix()
        for value in config["forbiddenHostPrefixes"]:
            if re.search(r'["\x27]'+re.escape(value)+r'(?:[."\x27])',source):
                errors.append("Concrete host contract "+value+" in "+path.relative_to(root).as_posix())
        for key in config.get("reviewOnlyLiteralKeys",[]):
            if '"'+key+'"' in source:print("Review host-setting literal "+key+" in "+str(path.relative_to(root)))
# Keep the pack separate from base build wiring, without banning named classes forever.
for artifact in ("ui","hook","core"):
    definition=(root/"common-build"/artifact/"build.gradle").read_text()
    if "common-media/src" in definition or "common-services/src" in definition:errors.append("Optional source pack wired into base "+artifact)
if (root/"common-build/core-sources.json").exists() or (root/"common-build/sdk-hook/build.gradle").exists():
    errors.append("Old duplicate source staging or aggregate Hook build present")
for owner in ("CommonEarlyConfig","CommonProcessLog","CallbackBoundary","FailureFuse"):
    if not (root/f"common-core/src/main/java/com/yagay/hook/{owner}.java").is_file():
        errors.append("Core primitive not owned by Core: "+owner)
for directory in ("common-core/src/main/java","common-core/src/android/java"):
    for path in (root/directory).rglob("*.java"):
        if '"com.yagay.YSuite' in path.read_text():errors.append("Implicit YSuite host: "+str(path))
if errors:raise SystemExit("\n".join(errors))
print("YCommon host boundary and optional-source inventory passed")
