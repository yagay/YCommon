"""Compare existing AAR public/protected declarations and JVM descriptors."""
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile
import zipfile


def read_surface(dump, names):
    blocks = re.findall(r'(?m)^([^\s][^\n]* \{)\n((?:[^\n]*\n)*?)^\}', dump)
    if len(blocks) != len(names):
        raise ValueError(f"javap returned {len(blocks)} declarations for {len(names)} classes")
    result = {}
    for name, (header, body) in zip(names, blocks):
        if not re.search(rf'\b(class|interface|enum) {re.escape(name)}(?=[\s<])', header):
            raise ValueError(f"javap returned the wrong declaration for {name}: {header}")
        surface = ["type " + header.removesuffix(" {")]
        pending = None
        for line in body.splitlines():
            if line.startswith("  ") and not line.startswith("   ") and line.endswith(";"):
                pending = line.strip().removesuffix(";")
            elif line.strip().startswith("descriptor:"):
                if pending is None:
                    raise ValueError(f"Unexpected JVM descriptor for {name}")
                surface.append(f"{line.split(':',1)[1].strip()} {pending}")
                pending = None
        if pending is not None:
            raise ValueError(f"Incomplete JVM signature for {name}")
        result[name] = sorted(surface)
    return result


def extract(aar, names):
    javap = shlex.split(os.environ.get("YCOMMON_JAVAP", "javap"))
    with tempfile.TemporaryDirectory() as tmp:
        jar = Path(tmp) / "classes.jar"
        with zipfile.ZipFile(aar) as archive:
            jar.write_bytes(archive.read("classes.jar"))
        dump = subprocess.check_output([*javap, "-protected", "-s", "-classpath", str(jar), *names], text=True)
    return read_surface(dump, names)


def missing_signatures(expected, actual):
    return [f"{name}: {member}" for name, desired in expected.items()
            for member in sorted(set(desired) - set(actual.get(name, ())))]
