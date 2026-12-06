#!/usr/bin/env python3
"""Check the named public surface in both independently built AARs.
Consumer builds remain the source-signature compatibility test, not this inventory.
"""
import json
from pathlib import Path
import subprocess
import tempfile
import zipfile

root = Path(__file__).resolve().parent
contract = json.loads((root / "api-contract.json").read_text())
version = json.loads((root.parent / "common-version.json").read_text())
assert version["sourceLayout"] == 1
assert set(version["artifacts"]) == set(contract)
with tempfile.TemporaryDirectory() as tmp:
    for module, classes in contract.items():
        aar = root / module / "build/outputs/aar" / (module + "-release.aar")
        with zipfile.ZipFile(aar) as archive:
            jar = Path(tmp) / (module + ".jar")
            jar.write_bytes(archive.read("classes.jar"))
        for cls, required in classes.items():
            signature = subprocess.check_output(["javap", "-public", "-classpath", str(jar), cls], text=True)
            for method in required:
                if method not in signature:
                    raise SystemExit(f"{module}: missing public API {cls}.{method}")
        print(f"{module}: {len(classes)} required classes verified")
print("YCommon " + version["version"] + " API inventory passed")
