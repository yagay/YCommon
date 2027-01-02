#!/usr/bin/env python3
"""Contract test for the read-only YCommon 0.x -> 1.x migration report tool."""
import json
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TOOL = ROOT / "tools" / "ycommon_migrate.py"


def run(path: Path):
    result = subprocess.run(
        [sys.executable, str(TOOL), str(path), "--json"],
        capture_output=True, text=True, check=False,
    )
    return result.returncode, json.loads(result.stdout)


with tempfile.TemporaryDirectory() as tmp:
    legacy = Path(tmp) / "Legacy"
    (legacy / "app").mkdir(parents=True)
    (legacy / "gradle").mkdir()
    (legacy / "gradle" / "ycommon-runtime.gradle").write_text("// legacy\n", encoding="utf-8")
    (legacy / "ycommon-runtime.lock.json").write_text(
        json.dumps({"version": "0.8.0", "commit": "abc"}), encoding="utf-8"
    )
    (legacy / "app" / "build.gradle.kts").write_text(
        "plugins { id(\"com.android.application\") }\n"
        "android { compileSdk = 35\n defaultConfig { minSdk = 26 } }\n"
        "dependencies { compileOnly(\"io.github.libxposed:api:102.0.0\") }\n",
        encoding="utf-8",
    )
    code, report = run(legacy)
    assert code == 1, report
    codes = {f["code"] for f in report["findings"]}
    assert "legacy-source-runtime" in codes, codes
    assert "legacy-lock" in codes, codes
    assert "compile-sdk-low" in codes, codes
    assert "min-sdk-low" in codes, codes
    assert report["suggested"]["profile"] == "hook-modern", report["suggested"]
    assert report["compileSdk"] == 35 and report["minSdk"] == 26

    clean = Path(tmp) / "Clean"
    (clean / "app").mkdir(parents=True)
    (clean / "ycommon.toml").write_text(
        "[project]\nid=\"demo\"\nprofile=\"standard\"\n[sdk]\nversion=\"1.0.0-rc.46\"\n",
        encoding="utf-8",
    )
    (clean / "app" / "build.gradle.kts").write_text(
        "android { compileSdk { version = release(37) { minorApiLevel = 0 } }\n"
        " defaultConfig { minSdk = 29 } }\n",
        encoding="utf-8",
    )
    code, report = run(clean)
    assert code == 0, report
    codes = {f["code"] for f in report["findings"]}
    assert codes == {"ready"}, codes

    (clean / "ycommon.toml").write_text(
        '[project]\nid="demo"\nprofile="hook-modern"\n[sdk]\nversion="0.13.2"\n[modules]\nhook=false\n',
        encoding="utf-8",
    )
    code,report=run(clean)
    assert code==1,report
    codes={f["code"] for f in report["findings"]}
    assert {"sdk-version-mismatch","module-dependency"}<=codes,codes

    (clean / "ycommon.toml").write_text(
        '[project]\nid="demo"\nprofile="hosted-full"\n[sdk]\nversion="'+report["targetVersion"]+'"\n',
        encoding="utf-8",
    )
    (clean / "app" / "build.gradle.kts").write_text(
        'android { compileSdk = 37; defaultConfig { minSdk = 29 } }\n'
        'dependencies { implementation("com.yagay.ycommon:common-core:0.13.2"); compileOnly("io.github.libxposed:api:100") }',
        encoding="utf-8",
    )
    code,report=run(clean)
    assert code==1,report
    codes={f["code"] for f in report["findings"]}
    assert {"sdk-artifact-version-mismatch","xposed-api-mismatch"}<=codes,codes
    assert len(report["suggested"]["modules"])==14,report

    (clean / "ycommon.toml").write_text(
        '[project]\nid="demo"\nprofile="minimal"\n[sdk]\nversion="'+report["targetVersion"]+'"\n[modules]\nweb=true\n',
        encoding="utf-8",
    )
    (clean / "app" / "build.gradle.kts").write_text(
        'android { compileSdk = 37; defaultConfig { minSdk = 29 } }\n'
        'dependencies { implementation("io.github.libxposed:api:102.0.0") }',
        encoding="utf-8",
    )
    code,report=run(clean)
    assert code==1,report
    codes={f["code"] for f in report["findings"]}
    assert {"module-dependency","xposed-framework-runtime"}<=codes,codes
    assert {"core","web","compose","ui","services","hook-modern","hook","dexkit"}<=set(report["suggested"]["modules"]),report
    assert "[modules]" in report["suggested"]["descriptor"] and 'web = true' in report["suggested"]["descriptor"],report
    assert report["suggested"]["descriptor"].count('version =')==1
    # The preview is data only, not an edit to the descriptor.
    assert 'profile="minimal"' in (clean/"ycommon.toml").read_text()

print("YCommon migration report tool contract passed")
