#!/usr/bin/env python3
"""Require documented entry points and preserve the verified public AAR surface."""
import argparse
import json
from pathlib import Path
from abi_guard import extract, missing_signatures

root = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--aar-root", type=Path, default=root,
                    help="path containing ui/build and hook/build outputs")
args = parser.parse_args()
baseline = json.loads((root / "api-baseline.json").read_text())
contract = json.loads((root / "api-contract.json").read_text())
version = json.loads((root.parent / "common-version.json").read_text())
if version["sourceLayout"] != 1 or set(version["artifacts"]) != set(contract) or set(contract) != set(baseline["modules"]):
    raise SystemExit("Unexpected AAR layout or API baseline modules")
for module, classes in contract.items():
    expected = baseline["modules"][module]
    aar = args.aar_root / module / "build/outputs/aar" / (module + "-release.aar")
    signature = extract(aar, sorted(set(classes) | set(expected)))
    missing = missing_signatures(expected, signature)
    if missing:
        raise SystemExit(f"{module}: incompatible AAR changes:\n" + "\n".join(missing))
    for cls, required in classes.items():
        for method in required:
            if not any(method in item for item in signature[cls]):
                raise SystemExit(f"{module}: missing public API {cls}.{method}")
    print(f"{module}: {len(classes)} required classes; {len(expected)} classes protected against API/ABI changes")
print(f"YCommon {version['version']} AAR compatibility passed (baseline {baseline['version']})")
