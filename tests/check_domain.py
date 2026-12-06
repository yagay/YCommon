#!/usr/bin/env python3
"""Reject migrated domain types and concrete host contracts in base runtime sources."""
import json
import re
from pathlib import Path
root=Path(__file__).resolve().parent.parent
config=json.loads((root/"tests/domain-boundary.json").read_text())
api=json.loads((root/"common-build/api-contract.json").read_text())
forbidden=set(config["forbiddenTypes"])
errors=[]
for artifact,classes in api.items():
    for name in classes:
        if name.split(".")[-1].split("$")[0] in forbidden:
            errors.append("Domain API in "+artifact+": "+name)
for directory in ("common-hook/src/main","common-ui/src/main"):
    for path in (root/directory).rglob("*"):
        if path.suffix not in (".kt",".java"):continue
        source=path.read_text(encoding="utf-8")
        for name in re.findall(r"\b(?:class|object|interface|record)\s+([A-Za-z_$][\w$]*)",source):
            if name in forbidden:errors.append("Domain type "+name+" in "+str(path.relative_to(root)))
        for value in config["forbiddenHostPrefixes"]:
            if re.search(r'["\x27]'+re.escape(value)+r'(?:[."\x27])',source):
                errors.append("Host-specific contract "+value+" in "+str(path.relative_to(root)))
        for key in config["forbiddenLiteralKeys"]:
            if '"'+key+'"' in source:errors.append("Host-specific setting "+key+" in "+str(path.relative_to(root)))
if errors:raise SystemExit("\n".join(errors))
print("YCommon domain boundary passed")
