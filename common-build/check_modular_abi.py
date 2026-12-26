#!/usr/bin/env python3
"""Protect the published modular SDK's public/protected JVM declarations.

Baseline generated from verified 0.14.0 CI AARs, not the sources under test.
Each signature is represented by a 128-bit SHA-256 prefix to keep the
checked-in baseline compact. Missing signatures fail closed.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shlex
import os
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
BASE = ROOT / "modular-abi-014"

def signature_hash(signature):
    return hashlib.sha256(signature.encode("utf-8")).hexdigest()[:32]

def surface(aar):
    with tempfile.TemporaryDirectory() as tmp:
        jar = Path(tmp) / "classes.jar"
        with zipfile.ZipFile(aar) as archive:
            jar.write_bytes(archive.read("classes.jar"))
        with zipfile.ZipFile(jar) as archive:
            names = sorted(n[:-6].replace("/", ".") for n in archive.namelist()
                           if n.endswith(".class") and n.startswith("com/yagay/")
                           and not re.search(r"\$\d", n))
        if not names:
            raise ValueError(f"No SDK classes: {aar}")
        out = {}
        for i in range(0, len(names), 50):
            batch = names[i:i + 50]
            dump = subprocess.check_output([*shlex.split(os.environ.get("YCOMMON_JAVAP", "javap")),
                    "-protected", "-s", "-classpath", str(jar), *batch], text=True)
            blocks = re.findall(r'(?m)^([^\s][^\n]* \{)\n((?:[^\n]*\n)*?)^\}', dump)
            if len(blocks) != len(batch):
                raise ValueError(f"Unexpected javap class count {len(blocks)} / {len(batch)}")
            for name, (header, body) in zip(batch, blocks):
                if not re.search(r'\b(class|interface|enum) ' + re.escape(name) + r'(?=[\s<])', header):
                    raise ValueError(f"Wrong javap declaration for {name}: {header}")
                if not header.startswith(("public ", "protected ")):
                    continue
                if name.rsplit(".", 1)[-1].split("$")[0] in ("R", "BuildConfig"):
                    continue
                members = ["type " + header.removesuffix(" {")]
                pending = None
                for line in body.splitlines():
                    stripped = line.strip()
                    if stripped.startswith(("public ", "protected ")) and stripped.endswith(";"):
                        if pending is not None:
                            raise ValueError(f"Missing descriptor: {name}")
                        pending = stripped[:-1]
                    elif stripped.startswith("descriptor:") and pending is not None:
                        members.append(stripped.split(":", 1)[1].strip() + " " + pending)
                        pending = None
                if pending is not None:
                    raise ValueError(f"Missing descriptor: {name}")
                out[name] = sorted(set(map(signature_hash, members)))
        return out

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repository", type=Path, default=ROOT / "build/sdk-repository")
    parser.add_argument("--version", default=json.loads((ROOT.parent / "common-version.json").read_text())["version"])
    parser.add_argument("--capture-014", action="store_true", help="Only for the verified historic distribution")
    args = parser.parse_args()
    artifacts = json.loads((ROOT.parent / "common-version.json").read_text())["sdkArtifacts"]
    total = 0
    if args.capture_014:
        if args.version != "0.14.0" or BASE.exists():
            raise SystemExit("Refusing baseline replacement")
        BASE.mkdir()
    for artifact in artifacts:
        if artifact == "common-bom":
            continue
        aar = args.repository / "com/yagay/ycommon" / artifact / args.version / f"{artifact}-{args.version}.aar"
        current = surface(aar)
        path = BASE / f"{artifact}.json"
        if args.capture_014:
            path.write_text(json.dumps(current, sort_keys=True, separators=(",", ":")) + "\n")
        old = json.loads(path.read_text())
        missing = [(cls, len(set(signatures) - set(current.get(cls, [])))) for cls, signatures in old.items()
                   if set(signatures) - set(current.get(cls, []))]
        if missing:
            raise SystemExit(f"{artifact}: missing/changed baseline JVM declarations: {missing}")
        print(f"{artifact}: {len(old)} classes / {sum(map(len, old.values()))} signatures retained")
        total += sum(map(len, old.values()))
    print(f"Modular SDK ABI: {total} declarations retained from 0.14.0")

if __name__ == "__main__":
    main()
