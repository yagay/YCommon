#!/usr/bin/env python3
"""Read-only local checkout inventory. Catalog is build metadata; no package authorization or auto-upgrades."""
import argparse
import json
import re
import subprocess
import tempfile
from pathlib import Path

def show(repo,ref,path):
    result=subprocess.run(["git","-C",str(repo),"show",f"{ref}:{path}"],text=True,capture_output=True)
    return result.stdout if result.returncode==0 else None

def inspect(repo,ref,target):
    pins={}
    for path in ("ycommon-runtime.lock.json","common-independent.lock.json","plugin-host/ycommon.lock.json"):
        raw=show(repo,ref,path)
        if raw:
            try:
                p=json.loads(raw)
                if p.get("repository")!="yagay/YCommon" or not re.fullmatch("[0-9a-f]{40}",p.get("commit","")):
                    raise ValueError("invalid pin")
                pins[path]={"version":p.get("version"),"commit":p["commit"]}
            except (ValueError,TypeError,KeyError):pins[path]={"invalid":True}
    decl=show(repo,ref,"ycommon.toml") or show(repo,ref,"app/ycommon.toml")
    version=re.search(r'^version\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+(?:-rc\.[0-9]+)?)"\s*$',decl or "",re.M)
    versions={p.get("version") for p in pins.values()}|({version.group(1)} if version else set())
    commits={p.get("commit") for p in pins.values()}
    state="MISSING" if not pins and not decl else "INVALID" if any("invalid" in p for p in pins.values()) or (decl and not version) else "MIXED" if len(versions)>1 or len(commits)>1 else "CURRENT" if versions=={target} else "REVIEW"
    return {"state":state,"pins":pins,"descriptorVersion":version.group(1) if version else None}

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--checkouts",type=Path,required=True,help="Directory containing repo-name checkouts and local branch refs")
    p.add_argument("--catalog",type=Path,default=Path(__file__).resolve().parents[1]/"management/projects.json")
    p.add_argument("--sdk",default=json.loads((Path(__file__).resolve().parents[1]/"common-version.json").read_text())["version"])
    p.add_argument("--ref-prefix",default="refs/heads/")
    p.add_argument("--fetch",action="store_true",help="Fetch catalog branches into isolated temporary repositories (read only on GitHub)")
    args=p.parse_args()
    rows=json.loads(args.catalog.read_text())["projects"]
    reports=[]
    temp=tempfile.TemporaryDirectory(prefix="yc-catalog-") if args.fetch else None
    if temp:
        args.checkouts=Path(temp.name)
        args.ref_prefix="refs/ycommon-audit/"
    for row in rows:
        repo=row["repository"];branch=row["branch"]
        if not re.fullmatch(r"yagay/[A-Za-z0-9_.-]+",repo) or not re.fullmatch(r"[A-Za-z0-9_./-]+",branch) or ".." in branch:raise ValueError("invalid catalog row")
        root=args.checkouts/repo.split("/")[-1];ref=args.ref_prefix+branch
        if temp:
            root.mkdir(exist_ok=True)
            if not (root/".git").exists():subprocess.run(["git","-C",str(root),"init","-q"],check=True)
            try:
                subprocess.run(["git","-C",str(root),"fetch","--no-tags","--depth=1","https://github.com/"+repo+".git","refs/heads/"+branch+":"+ref],capture_output=True,timeout=90,check=False)
            except subprocess.TimeoutExpired:pass
        sha=subprocess.run(["git","-C",str(root),"rev-parse","--verify",ref+"^{commit}"],capture_output=True,text=True) if root.is_dir() else None
        result=inspect(root,sha.stdout.strip(),args.sdk) if sha and sha.returncode==0 else {"state":"UNAVAILABLE"}
        reports.append({**row,"commit":sha.stdout.strip() if sha and sha.returncode==0 else None,**result})
    print(json.dumps({"sdk":args.sdk,"projects":reports},ensure_ascii=False,indent=2))
    if temp:temp.cleanup()
if __name__=="__main__":main()
