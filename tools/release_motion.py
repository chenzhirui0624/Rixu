#!/usr/bin/env python3
"""QA on a dedicated emulator only. Install the debug/test APKs as well as the
signed release. Leave the signed game's calm beach open. Stop screen recording.
Run e.g. python3 tools/release_motion.py --serial emulator-5558 --stick 195 1839 --out demo
Use --replay --out demo later, without adb. Times are Android monotonic ns.
"""
import argparse, csv, pathlib, re, subprocess, time
from measure_frames import sample, PACKAGE
from motion_test import stats
RELEASE = "cn.rixu.daily"
def capture(opt):
    assert re.fullmatch(r"emulator-\d+",opt.serial or "")
    assert opt.stick and len(opt.stick)==2
    adb=["adb","-s",opt.serial]
    def read(*args):
        return subprocess.check_output(adb+list(args),text=True).strip()
    def shell(cmd):
        return read("shell",cmd)
    name=read("emu","avd","name").splitlines()[0].strip()
    assert re.fullmatch("Rixu(26|30|36)",name) and shell("getprop ro.kernel.qemu")=="1"
    assert RELEASE+"/" in shell("dumpsys window | grep mCurrentFocus")
    assert "DEBUGGABLE" in shell("dumpsys package "+PACKAGE)
    pkg=shell("dumpsys package "+RELEASE)
    assert "DEBUGGABLE" not in pkg
    version=re.search(r"versionName=(.+)",pkg).group(1).strip()
    w,h=re.findall(r"(\d+)x(\d+)",shell("wm size"))[-1]
    candidates=[]
    for row in shell("dumpsys SurfaceFlinger --list").splitlines():
        n=row.strip()
        if n.startswith("RequestedLayerState{"):
            n=re.split(r"(?<=\d) (?:parentId|relativeParentId|z|layerStack)=",
                n.split("{",1)[1].rstrip("}"),maxsplit=1)[0]
        if RELEASE+"/" in n and "SurfaceView" in n and not n.startswith(("Background","Bounds")):
            candidates.append(n)
    layer=next((n for n in candidates if "(BLAST)" in n),candidates[0] if candidates else "")
    assert layer and list(sample(adb,layer)), "The game must be in the foreground"
    cmd=["shell","am","instrument","-w","-e","class","cn.rixu.daily.SignedInputTest#gameGestures",
        "-e","externalGame","RixuTestEmulator","-e","width",w,"-e","height",h,"-e","stickX",str(opt.stick[0]),
        "-e","stickY",str(opt.stick[1]),"-e","span",str(opt.span),"-e","jobs",str(opt.jobs),"-e","duty",str(opt.duty),
        PACKAGE+".test/androidx.test.runner.AndroidJUnitRunner"]
    out=opt.out
    out.parent.mkdir(exist_ok=True,parents=True)
    print(name,version,layer,flush=True)
    times=set(); dt=[]
    begin=last=time.monotonic()
    with subprocess.Popen(adb+cmd,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True) as runner:
        while True:
            try:
                answer,_=runner.communicate(timeout=.59)
                break
            except subprocess.TimeoutExpired:
                if time.monotonic()-begin>105:
                    runner.terminate()
                    raise RuntimeError("Timed out")
                times.update(sample(adb,layer))
                stamp=time.monotonic()
                dt.append(stamp-last);last=stamp
    times.update(sample(adb,layer))
    out.with_suffix(".result").write_text(answer)
    if "OK (1 test)" not in answer:raise RuntimeError(answer[-1400:])
    out.with_suffix(".raw").write_text("".join("%d\t%d\t%d\n"%r for r in sorted(times)))
    out.with_suffix(".tsv").write_text(read("exec-out","run-as",PACKAGE,"cat","files/gestures.tsv")+"\n")
    out.with_suffix(".info").write_text(f"AVD {name}\nVersion {version}\nSurface {layer}\nArguments {' '.join(cmd)}\nSampling gap {max(dt[1:],default=0):.4f} s\n")

def analyze(out):
    stamps=sorted({int(r.split()[1]) for r in out.with_suffix(".raw").read_text().splitlines()})
    results=[]
    for line in out.with_suffix(".tsv").read_text().splitlines():
        kind,*fields=line.split()
        if kind=="G":
            label,begin,end,n=fields
            begin=int(begin);end=int(end)
            # Count the entire held segment, retaining the transition out of
            # standby. The 0.4s with one finger left on screen is outside it.
            times=[p for p in stamps if begin<=p<=end]
            assert len(times)>10 and times[-1]-times[0]>.7*(end-begin)
            results.append([label,round((end-begin)/1e9,3),int(n),*stats(times)])
            print(*results[-1])
        if kind=="C":
            jobs,duty,duration,cpu,_=map(int,fields)
            print("workers",jobs,"duty",duty,"effective CPU cores",round(cpu/duration,2))
    assert len(results)==6
    with out.with_suffix(".csv").open("w",newline="") as f:
        wr=csv.writer(f)
        wr.writerow("action seconds motions frames fps p50 p95 p99 max gt34 gt50 gt100".split())
        wr.writerows(results)
if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial")
    p.add_argument("--out",required=True,type=pathlib.Path)
    p.add_argument("--stick",nargs=2,type=int)
    p.add_argument("--jobs",type=int,choices=range(4),default=2)
    p.add_argument("--duty",type=int,default=85)
    p.add_argument("--span",type=int,default=5000)
    p.add_argument("--replay",action="store_true")
    o=p.parse_args()
    if not o.replay:
        assert 1500<=o.span<=9500 and 0<=o.duty<=100
        capture(o)
    analyze(o.out)
