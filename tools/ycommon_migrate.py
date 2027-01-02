#!/usr/bin/env python3
"""Read-only YCommon 0.x -> 1.x migration report for one or more Android project directories.

The tool never edits a project. It inspects build files, legacy source-runtime pins and SDK
levels, then suggests a 1.x profile/module set and concrete migration steps.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import tomllib
from pathlib import Path
from typing import Any

METADATA = json.loads((Path(__file__).resolve().parent.parent / "common-version.json").read_text(encoding="utf-8"))
TARGET_COMPILE_SDK = METADATA["compileSdk"]
TARGET_MIN_SDK = METADATA["minSdk"]
TARGET_VERSION = METADATA["version"]
ALL_MODULES = [artifact.removeprefix("common-") for artifact in METADATA["artifacts"]]
PROFILES = METADATA["profiles"]
DEPENDENCIES = METADATA["moduleDependencies"]
XPOSED_API = METADATA["lsposedApiVersion"]


def closure(modules: list[str]) -> list[str]:
    out = set(modules) | {"core"}
    pending = list(out)
    while pending:
        for dependency in DEPENDENCIES[pending.pop()]:
            if dependency not in out:
                pending.append(dependency)
                out.add(dependency)
    return [module for module in ALL_MODULES if module in out]


def descriptor_preview(project_id: str, profile: str, modules: list[str]) -> str:
    lines = ["[project]", f'id = "{project_id}"', f'profile = "{profile}"',
             "", "[sdk]", f'version = "{TARGET_VERSION}"', "", "[modules]"]
    # Full explicit selection; the existing plugin manifest settings are NOT
    # copied automatically. This is a proposed SDK fragment, not a file edit.
    lines.extend(f"{module} = {'true' if module in modules else 'false'}" for module in ALL_MODULES)
    return "\n".join(lines) + "\n"


def read(path: Path, limit: int = 200_000) -> str:
    try:
        with path.open("r", encoding="utf-8", errors="replace") as source:
            return source.read(limit)
    except OSError:
        return ""


def first_match(pattern: str, text: str) -> str | None:
    found = re.search(pattern, text)
    return found.group(1).strip() if found else None


def find_build_file(root: Path, *names: str) -> Path | None:
    for name in names:
        for candidate in (root / name, root / "app" / name):
            if candidate.is_file():
                return candidate
    return None


def scan_project(root: Path) -> dict[str, Any]:
    root = root.resolve()
    settings = find_build_file(root, "settings.gradle.kts", "settings.gradle")
    app_build = find_build_file(root, "app/build.gradle.kts", "app/build.gradle", "build.gradle.kts", "build.gradle")
    build_text = "\n".join(read(p) for p in sorted({p for p in (settings, app_build, root / "build.gradle.kts", root / "build.gradle") if p and p.is_file()}))
    build_text += "\n" + read(root / "gradle" / "libs.versions.toml")
    app_text = read(app_build) if app_build else build_text
    runtime_gradle = root / "gradle" / "ycommon-runtime.gradle"
    runtime_lock = root / "ycommon-runtime.lock.json"
    independent_lock = root / "common-independent.lock.json"
    independent_dir = root / "common-independent"
    toml = next((p for p in (root / "ycommon.toml", root / "app" / "ycommon.toml") if p.is_file()), None)

    descriptor = {}
    descriptor_error = False
    if toml:
        try:
            if toml.stat().st_size > 32768:
                raise ValueError("descriptor size")
            descriptor = tomllib.loads(toml.read_text(encoding="utf-8"))
        except (ValueError, OSError):
            descriptor_error = True
    project_spec = descriptor.get("project", {})
    sdk_spec = descriptor.get("sdk", {})
    overrides = descriptor.get("modules", {})
    if not all(isinstance(value, dict) for value in (project_spec,sdk_spec,overrides)):
        descriptor_error=True
        project_spec,sdk_spec,overrides={},{},{}
    declared_profile=project_spec.get("profile","minimal")
    declared_version=sdk_spec.get("version")
    lock_info: dict[str, Any] = {}
    for lock in (runtime_lock, independent_lock):
        if lock.is_file():
            try:
                data = json.loads(read(lock) or "{}")
                if not isinstance(data, dict):
                    raise ValueError("invalid lock")
                lock_info[lock.name] = {k: data.get(k) for k in ("version", "commit", "repository") if data.get(k)}
            except (ValueError, TypeError):
                lock_info[lock.name] = {"error": "invalid JSON"}

    legacy_sources = []
    if runtime_gradle.is_file():
        legacy_sources.append("gradle/ycommon-runtime.gradle")
    if runtime_lock.is_file():
        legacy_sources.append("ycommon-runtime.lock.json")
    if independent_lock.is_file():
        legacy_sources.append("common-independent.lock.json")
    if independent_dir.is_dir():
        legacy_sources.append("common-independent/")
    for pattern in (
        r"common-(?:ui|hook|media|core)/src/main",
        r"common-ui/build/outputs/aar",
        r"useIndependentCommon|useCommonAar|commonRoot\s*=",
    ):
        if re.search(pattern, build_text):
            legacy_sources.append("source-set/AAR wiring: " + pattern)

    compile_sdk = (
        first_match(r"compileSdk\s*=\s*(\d+)", app_text)
        or first_match(r"compileSdk\s+(\d+)", app_text)
        or first_match(r"compileSdk\s*\{\s*version\s*=\s*release\((\d+)", app_text)
    )
    min_sdk = first_match(r"minSdk(?:\s*=\s*|\s+)(\d+)", app_text)
    agp = first_match(r"com\.android\.(?:application|library)[\"']?\s+version\s+[\"']([^\"']+)", build_text)
    if not agp:
        agp = first_match(r"agp\s*=\s*[\"']([^\"']+)", build_text)

    uses_modern_xposed = bool(re.search(r"io\.github\.libxposed|extends\s+XposedModule|libxposed", build_text + "\n" + app_text))
    uses_legacy_xposed = bool(re.search(r"de\.robv\.android\.xposed|IXposedHookLoadPackage|XSharedPreferences", app_text + "\n" + build_text))
    uses_compose = bool(re.search(r"org\.jetbrains\.kotlin\.plugin\.compose|androidx\.compose|compose\s*=\s*true|buildFeatures\s*\{[^}]*compose", app_text))
    uses_web = bool(re.search(r"androidx\.webkit|WebView|GeckoView", app_text))
    uses_media = bool(re.search(r"androidx\.media3|Media3|ExoPlayer|MediaProjection", app_text))
    uses_services = bool(re.search(r"okhttp|YAndroidStorage|BackupCoordinator|Shizuku|libsu|RootShell|PrivilegeCoordinator|YHttpClient", app_text + "\n" + build_text))
    uses_androidx = bool(re.search(r"androidx\.work|DataStore|Room|androidx\.room|lifecycle", app_text))
    uses_hosted = declared_profile == "hosted-full" or bool(re.search(r"hosted-full|YHostedPluginStore|YHostedServices|\.yplugin|ycommonExportHostedClasspath", app_text + "\n" + build_text))
    uses_dexkit = bool(re.search(r"common-dexkit|YDexKitBackend|DexKit|dexkit", app_text + "\n" + build_text))

    modules: list[str] = ["core"]
    profile = "minimal"
    if uses_hosted:
        profile = "hosted-full"
        modules = list(ALL_MODULES)
    else:
        if uses_modern_xposed or uses_legacy_xposed or uses_dexkit:
            profile = "hook-modern" if (uses_modern_xposed or uses_dexkit) else "hook"
            modules = ["core", "hook"]
            if uses_modern_xposed or uses_dexkit:
                modules += ["hook-modern", "dexkit"]
        if uses_compose:
            modules += ["ui", "compose"]
        if uses_web:
            modules += ["web"]
        if uses_media:
            modules += ["media"]
        if uses_services:
            modules += ["services"]
        if uses_androidx:
            modules += ["androidx"]
        if uses_services and profile == "minimal": profile = "standard"
        modules = closure(modules)

    findings: list[dict[str, str]] = []
    if legacy_sources:
        findings.append({"code": "legacy-source-runtime", "severity": "error",
                         "message": "Remove old source loader/AAR wiring before applying the 1.x Gradle plugin: " + ", ".join(sorted(set(legacy_sources)))})
    for name, info in lock_info.items():
        if info.get("error"):
            findings.append({"code":"invalid-lock","severity":"error","message":f"{name} is not a valid lock object"})
        version = info.get("version")
        if version and not str(version).startswith("1."):
            findings.append({"code": "legacy-lock", "severity": "error",
                             "message": f"{name} pins YCommon {version}; re-pin or migrate to 1.x after reviewing the migration checklist"})
    if not toml:
        findings.append({"code": "missing-ycommon-toml", "severity": "warn",
                         "message": "Add ycommon.toml with project.id, sdk.version, profile and explicit modules after migration"})
    if toml:
        if descriptor_error:
            findings.append({"code":"invalid-descriptor","severity":"error","message":"Invalid or oversized ycommon.toml"})
        else:
            if not isinstance(project_spec.get("id"),str) or not re.fullmatch(r"[a-z][a-z0-9_.-]{0,63}",project_spec["id"]):
                findings.append({"code":"invalid-project-id","severity":"error","message":"Invalid or missing project.id"})
            if declared_version != TARGET_VERSION:
                findings.append({"code":"sdk-version-mismatch","severity":"error","message":f"Descriptor must be reviewed and pinned to {TARGET_VERSION} for this migration"})
            if not isinstance(declared_profile,str) or declared_profile not in PROFILES:
                findings.append({"code":"invalid-profile","severity":"error","message":"Unknown YCommon profile"})
            elif any(key not in ALL_MODULES or type(value) is not bool for key,value in overrides.items()):
                findings.append({"code":"invalid-module-selection","severity":"error","message":"Unknown module or non-boolean module selection"})
            else:
                chosen=set(PROFILES[declared_profile])
                for key,value in overrides.items():
                    if value: chosen.add(key)
                    else: chosen.discard(key)
                missing={"core"}-chosen
                for module in chosen:
                    missing.update(set(DEPENDENCIES.get(module,[]))-chosen)
                if declared_profile=="hosted-full": missing.update(set(ALL_MODULES)-chosen)
                if missing:
                    findings.append({"code":"module-dependency","severity":"error","message":"Missing explicitly required SDK modules: "+", ".join(sorted(missing))})
                # Preserve a valid existing profile and explicitly selected modules,
                # even when the static scanner sees no direct use of them.
                profile=declared_profile
                modules=closure(list(set(modules)|chosen))
    explicit_versions=set(re.findall(r"com\.yagay\.ycommon:common-[a-z-]+:([0-9]+\.[0-9]+\.[0-9]+(?:-rc\.[0-9]+)?)",build_text))
    if re.search(r"com\.yagay\.ycommon:common-[a-z-]+:(?:[^\s\"']*\+|latest[.][a-z]+)",build_text):
        findings.append({"code":"dynamic-sdk-version","severity":"error","message":"Dynamic SDK versions are not supported"})
    if explicit_versions-{TARGET_VERSION}:
        findings.append({"code":"sdk-artifact-version-mismatch","severity":"error","message":"Explicit Maven dependencies do not match target SDK; align BOM and all modules"})
    xposed_versions=set(re.findall(r"io\.github\.libxposed:api:([^\s\"')]+)",build_text))
    if uses_modern_xposed:
        xposed_versions.update(re.findall(r'(?m)^\s*libxposed\s*=\s*["\']([^"\']+)["\']',build_text))
    if any(v!=XPOSED_API for v in xposed_versions):
        findings.append({"code":"xposed-api-mismatch","severity":"error","message":f"YCommon hook-modern requires libxposed API {XPOSED_API}; do not package framework classes"})
    if re.search(r'\b(?:implementation|api|runtimeOnly|[A-Za-z0-9_]+(?:Implementation|Api|RuntimeOnly))\s*\(?\s*["\']io\.github\.libxposed:api:',build_text):
        findings.append({"code":"xposed-framework-runtime","severity":"error","message":"libxposed API must use compileOnly, not a runtime dependency; verify resolved classpaths via ycommonDoctor"})
    if compile_sdk is None:
        findings.append({"code": "unknown-compile-sdk", "severity": "warn", "message": "Could not read compileSdk from build files"})
    elif int(compile_sdk) < TARGET_COMPILE_SDK:
        findings.append({"code": "compile-sdk-low", "severity": "error",
                         "message": f"compileSdk {compile_sdk} is below the 1.x baseline {TARGET_COMPILE_SDK}; upgrade AGP/compileSdk or use a compatibility branch"})
    if min_sdk is None:
        findings.append({"code": "unknown-min-sdk", "severity": "warn", "message": "Could not read minSdk from build files"})
    elif int(min_sdk) < TARGET_MIN_SDK:
        findings.append({"code": "min-sdk-low", "severity": "error",
                         "message": f"minSdk {min_sdk} is below YCommon minSdk {TARGET_MIN_SDK}; raise minSdk or keep the legacy SDK for that app"})
    if uses_legacy_xposed:
        findings.append({"code": "legacy-xposed", "severity": "warn",
                         "message": "Legacy de.robv.android.xposed/XSharedPreferences detected; migrate to libxposed API 102 or keep the legacy hook path outside 1.x hook-modern"})
    if uses_hosted:
        findings.append({"code": "hosted-full", "severity": "info",
                         "message": "Hosted plugins require the full 14-module hosted-full profile and exported hosted classpath"})
    if not findings:
        findings.append({"code": "ready", "severity": "info", "message": "No blocking legacy wiring detected; verify on a real device before release"})

    project_id=project_spec.get("id")
    if not isinstance(project_id,str) or not re.fullmatch(r"[a-z][a-z0-9_.-]{0,63}",project_id):
        project_id=re.sub(r"[^a-z0-9_.-]","-",root.name.lower())
        if not project_id or not project_id[0].isalpha():
            project_id="app-"+project_id
        project_id=project_id[:64]
    return {
        "project": str(root),
        "name": root.name,
        "targetVersion": TARGET_VERSION,
        "settings": str(settings) if settings else None,
        "appBuild": str(app_build) if app_build else None,
        "ycommonToml": str(toml) if toml else None,
        "locks": lock_info,
        "legacyWiring": sorted(set(legacy_sources)),
        "compileSdk": int(compile_sdk) if compile_sdk else None,
        "minSdk": int(min_sdk) if min_sdk else None,
        "agp": agp,
        "detected": {
            "modernXposed": uses_modern_xposed,
            "legacyXposed": uses_legacy_xposed,
            "compose": uses_compose,
            "web": uses_web,
            "media": uses_media,
            "services": uses_services,
            "androidx": uses_androidx,
            "hosted": uses_hosted,
            "dexkit": uses_dexkit,
        },
        "suggested": {"profile": profile, "modules": modules,
                      "descriptor": descriptor_preview(project_id,profile,modules)},
        "findings": findings,
    }


def render_text(report: dict[str, Any]) -> str:
    lines = [f"== {report['name']} ==", f"path: {report['project']}"]
    if report["ycommonToml"]:
        lines.append("ycommon.toml: present")
    else:
        lines.append("ycommon.toml: missing")
    if report["locks"]:
        for name, info in report["locks"].items():
            lines.append(f"lock {name}: {info}")
    lines.append(f"compileSdk={report['compileSdk']} minSdk={report['minSdk']} agp={report['agp']}")
    lines.append(f"detected: {', '.join(k for k, v in report['detected'].items() if v) or 'none'}")
    lines.append(f"suggested profile: {report['suggested']['profile']} modules: {','.join(report['suggested']['modules'])}")
    for finding in report["findings"]:
        lines.append(f"[{finding['severity']}] {finding['code']}: {finding['message']}")
    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("paths", nargs="*", default=["."], help="Android project directories")
    parser.add_argument("--json", action="store_true", help="Print JSON instead of text")
    parser.add_argument("--output", type=Path, help="Optional report file (read-only scan otherwise)")
    args = parser.parse_args(argv)
    roots = [Path(p) for p in args.paths] or [Path(".")]
    reports = []
    for root in roots:
        if not root.is_dir():
            print(f"not a directory: {root}", file=sys.stderr)
            return 2
        reports.append(scan_project(root))
    output = json.dumps(reports if len(reports) != 1 else reports[0], ensure_ascii=False, indent=2) if args.json \
        else "\n\n".join(render_text(r) for r in reports)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(output + "\n", encoding="utf-8")
        print(f"wrote {args.output}")
    else:
        print(output)
    return 1 if any(f["severity"] == "error" for r in reports for f in r["findings"]) else 0


if __name__ == "__main__":
    raise SystemExit(main())
