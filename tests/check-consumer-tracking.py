"""Exercise the actual resolver stanza from the reusable workflow offline."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import textwrap

root=Path(__file__).resolve().parents[1]
workflow=(root/".github/workflows/track-consumer.yml").read_text()
plan=textwrap.dedent(workflow.split("      - name: Resolve an immutable forward-only candidate",1)[1]
    .split("python3 - <<'PY'\n",1)[1].split("\n          PY",1)[0])
compile(plan,"track-consumer.yml resolver","exec")
assert 'permissions:\n      contents: read' in workflow.split("  test:",1)[1].split("  promote:",1)[0]
promote=workflow.split("  promote:",1)[1]
assert "needs.test.result == 'success'" in promote and "contents: write" in promote
assert "git push origin" in promote and "--force" not in promote
assert "RELEASE_PUBLISH_TOKEN" not in workflow and "secrets." not in workflow

def initial(path):
    path.mkdir()
    subprocess.run(["git","init","-q",str(path)],check=True)
def git(path,*args):
    return subprocess.check_output(["git","-C",str(path),*args],text=True).strip()
def commit(path):
    git(path,"add",".")
    git(path,"-c","user.name=fixture","-c","user.email=fixture@example.invalid","commit","-qm","fixture")
    return git(path,"rev-parse","HEAD")
def write(path, obj):
    path.write_text(json.dumps(obj))

with tempfile.TemporaryDirectory() as tmp:
    tmp=Path(tmp); sdk=tmp/"candidate"; app=tmp/"consumer"; out=tmp/"out"
    initial(sdk);initial(app)
    manifest=sdk/"common-version.json"; lock=app/"ycommon-runtime.lock.json"
    write(manifest,dict(version="0.8.0",apiMajor=0,sourceLayout=1));old=commit(sdk)
    write(manifest,dict(version="0.13.1",apiMajor=0,sourceLayout=1));new=commit(sdk)
    def resolve(pin,repo="yagay/Xhongguo"):
        write(lock,pin);base=commit(app) if git(app,"status","--porcelain") else git(app,"rev-parse","HEAD")
        out.write_text("")
        result=subprocess.run([sys.executable,"-c",plan],cwd=tmp,text=True,capture_output=True,
            env={**os.environ,"TARGET":"rewrite","REPO":repo,"GITHUB_OUTPUT":str(out)})
        return result,dict(line.split("=",1) for line in out.read_text().splitlines()),base
    pin=dict(repository="yagay/YCommon",commit=old,version="0.8.0",legacyHook=False)
    result,bindings,base=resolve(pin)
    assert result.returncode==0,result.stderr
    assert bindings==dict(target="rewrite",base=base,sdk=new,version="0.13.1",update="true",legacy="false")
    result,bindings,_=resolve({**pin,"commit":new,"version":"0.13.1"})
    assert result.returncode==0 and bindings["update"]=="false"
    result,bindings,_=resolve({**pin,"version":"0.13.1"})
    assert result.returncode!=0 and "does not match" in result.stderr and not bindings
    result,bindings,_=resolve({**pin,"legacyHook":True})
    assert result.returncode!=0 and not bindings
    write(app/"common-independent.lock.json",dict(repository="yagay/YCommon",commit=new,version="0.13.1"))
    result,bindings,_=resolve({**pin,"legacyHook":True},repo="yagay/YDouyin")
    assert result.returncode!=0 and "Both YDouyin locks" in result.stderr and not bindings
    write(manifest,dict(version="1.0.0",apiMajor=1,sourceLayout=1));commit(sdk)
    result,bindings,_=resolve(pin)
    assert result.returncode!=0 and "API major" in result.stderr and not bindings
print("Consumer tracking: immutable forward pin, no-op, mislabeled pin, broken mirror lock, incompatible API and job boundary passed")
