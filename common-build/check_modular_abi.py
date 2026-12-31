#!/usr/bin/env python3
"""Export or check the modular SDK public/protected JVM declarations.

Capture candidate surfaces from actual published AARs for review.
Each signature is represented by a 128-bit SHA-256 prefix to keep the
baseline compact. When a reviewed baseline is provided, missing signatures fail closed.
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
                           and not re.search(r"\$\d", n)
                           and "ComposableSingletons$" not in n)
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
                        method = pending.split("(", 1)[0].rsplit(" ", 1)[-1]
                        if not re.search(r"access\$.*\$lambda\$\d+$", method):
                            members.append(stripped.split(":", 1)[1].strip() + " " + pending)
                        pending = None
                if pending is not None:
                    raise ValueError(f"Missing descriptor: {name}")
                out[name] = sorted(set(map(signature_hash, members)))
        return out

def resource_symbols(aar):
    with zipfile.ZipFile(aar) as archive:
        if "R.txt" not in archive.namelist():
            return []
        # Compare type/name, never generated integer resource IDs.
        return sorted(set(" ".join(line.split()[:3]) for line in archive.read("R.txt").decode().splitlines()
                          if len(line.split()) >= 3))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repository", type=Path, default=ROOT / "build/sdk-repository")
    parser.add_argument("--version", default=json.loads((ROOT.parent / "common-version.json").read_text())["version"])
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--capture", type=Path, help="Write a new candidate surface from published AARs")
    modes.add_argument("--baseline", type=Path, help="Compare against an explicitly reviewed baseline")
    args = parser.parse_args()
    artifacts = json.loads((ROOT.parent / "common-version.json").read_text())["sdkArtifacts"]
    total = 0
    if args.capture:
        args.capture.mkdir(parents=True, exist_ok=False)
    for artifact in artifacts:
        if artifact == "common-bom":
            continue
        aar = args.repository / "com/yagay/ycommon" / artifact / args.version / f"{artifact}-{args.version}.aar"
        current = surface(aar)
        resources = resource_symbols(aar)
        if not current:
            raise SystemExit(f"{artifact}: no public SDK declarations")
        if args.capture:
            path = args.capture / f"{artifact}.json"
            path.write_text(json.dumps(current, sort_keys=True, separators=(",", ":")) + "\n")
            (args.capture/f"{artifact}.resources.json").write_text(json.dumps(resources)+"\n")
            old = current
        else:
            old = {cls: signatures for cls, signatures in json.loads((args.baseline / f"{artifact}.json").read_text()).items()
                   if "ComposableSingletons$" not in cls}
            missing = [(cls, len(set(signatures) - set(current.get(cls, [])))) for cls, signatures in old.items()
                       if set(signatures) - set(current.get(cls, []))]
            old_resources=json.loads((args.baseline/f"{artifact}.resources.json").read_text())
            missing_resources=set(old_resources)-set(resources)
            if missing_resources:
                raise SystemExit(f"{artifact}: missing resources: {sorted(missing_resources)}")
            if missing:
                raise SystemExit(f"{artifact}: missing/changed baseline JVM declarations: {missing}")
        print(f"{artifact}: {len(old)} classes / {sum(map(len, old.values()))} declarations")
        total += sum(map(len, old.values()))
    print(f"Modular SDK ABI: {total} declarations {'captured' if args.capture else 'retained'} ({args.version})")

if __name__ == "__main__":
    main()
