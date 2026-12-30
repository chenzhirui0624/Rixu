#!/usr/bin/env python3
"""Instrument walk + orbit + area changes with bounded CPU competition, on a test emulator only.
Usage: install the debug app and test APK; run python3 tools/motion_test.py --serial emulator-5558 --out sample
Reads the test app's counters and, where available, the presentation timestamps for its game surface.
"""
import argparse,csv,math,re,statistics,subprocess,time
from pathlib import Path
from measure_frames import PACKAGE,sample,find_layer

def capture(args):
    adb=['adb','-s',args.serial]
    assert args.serial.startswith('emulator-')
    out=args.out
    out.parent.mkdir(exist_ok=True,parents=True)
    check=subprocess.check_output(adb+['shell','dumpsys package '+PACKAGE],text=True)
    assert 'DEBUGGABLE' in check, 'Use only a dedicated emulator with a debug build'
    build=re.search('versionName=(.+)',check).group(1).strip()
    cmd=['shell','am','instrument','-w','-e','class','cn.rixu.daily.WalkTest#pressureTour','-e','stress','yes']
    for k in ('quality','jobs','duty','span','sequence','blocks','palette','ticker','uiDelay'):
        v=getattr(args,k)
        if v is not None:cmd+=['-e',k,str(v)]
    cmd+=[PACKAGE+'.test/androidx.test.runner.AndroidJUnitRunner']
    samples=set()
    layer=''
    polling=[]
    begin=time.monotonic();last=begin
    with subprocess.Popen(adb+cmd,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True) as runner:
        while True:
            try:
                answer,_=runner.communicate(timeout=.64)
                break
            except subprocess.TimeoutExpired:
                if time.monotonic()-begin>100+args.length*(args.span/1000+8):
                    runner.terminate()
                    raise RuntimeError("Instrumented run timed out")
                if not layer:layer=find_layer(adb)
                if layer:
                    samples.update(sample(adb,layer))
                    stamp=time.monotonic()
                    polling.append(stamp-last)
                    last=stamp
    out.with_suffix('.result').write_text(answer)
    if 'OK (1 test)' not in answer:raise RuntimeError(answer[-1600:])
    raw=subprocess.check_output(adb+['exec-out','run-as',PACKAGE,'cat','files/pressure.tsv'],text=True)
    out.with_suffix('.tsv').write_text(raw)
    out.with_suffix('.raw').write_text(''.join('%d\t%d\t%d\n'%r for r in sorted(samples)))
    out.with_suffix('.info').write_text(f'Android API {subprocess.check_output(adb+["shell","getprop ro.build.version.sdk"],text=True).strip()}\nVersion {build}\nSurface {layer}\nArguments {" ".join(cmd)}\nSampling gap {max(polling[1:],default=0):.4f} s\n')
    return out

def percentile(ordered,p):
    return ordered[round((len(ordered)-1)*p)] if ordered else 0
def stats(stamps):
    intervals=sorted((b-a)/1e6 for a,b in zip(stamps,stamps[1:]))
    if not intervals:return [0]*9
    return [len(stamps),round(1000/statistics.mean(intervals),2),
        *[round(percentile(intervals,p),2) for p in (.5,.95,.99,1)],*[sum(i>x for i in intervals) for x in (34,50,100)]]
def analyze(out):
    stamps=sorted({int(line.split()[1]) for line in out.with_suffix('.raw').read_text().splitlines()})
    parts=[];ts=[];busy=[];tot=[]
    for line in out.with_suffix('.tsv').read_text().splitlines():
        r=line.split()
        if r[0]=='S':parts.append(r[1:]);ts.append([]);busy.append([])
        if r[0]=='F':
            ts[int(r[1])].append(int(r[2]));busy[int(r[1])].append(int(r[3])/1e6)
        if r[0]=='C':
            tot=r[1:]
            print('workers',r[1],'duty',r[2],'effective CPU cores',round(int(r[4])/int(r[3]),2))
    assert tot and len(parts)>0
    rows=[];all_g=[]
    for i,r in enumerate(parts):
        seq,area,a,b,c,n,width,aa,hit,dist,pan,inputs,cache,load=r
        assert int(n)==len(ts[i])
        a,b,c=map(int,(a,b,c))
        g=[v for v in ts[i] if b<=v<=c]
        shown=[v for v in stamps if b<=v<=c]
        assert len(g)>1
        assert all(b>a for a,b in zip(g,g[1:]))
        delays=sorted(busy[i])
        prior=next((v for v in reversed(stamps) if v<=a),0)
        stream=[prior]+[v for v in stamps if a<v<=min(c,b+120000000)]
        crossing=max(((y-x)/1e6 for x,y in zip(stream,stream[1:])),default=0) if prior else 0
        rows.append([int(seq),int(area),int(width),aa,hit,round(float(dist),2),int(inputs),round(int(load)/1e6,2),
            round((b-a)/1e6,2),round(crossing,2),int(cache),round(percentile(delays,.95),3),round(delays[-1],3),*stats(g),*stats(shown)])
        all_g.extend(ts[i])
    columns=['frames','fps','p50','p95','p99','max','gt34','gt50','gt100']
    with out.with_suffix('.csv').open('w',newline='') as f:
        w=csv.writer(f)
        w.writerow('seq area width smooth cached meters inputs prepareMs readyMs transitionMaxMs meshBytes drawP95 drawMax'.split()+['gl_'+k for k in columns]+['shown_'+k for k in columns])
        w.writerows(rows)
    full=[p for p in stamps if int(parts[0][2])<=p<=int(parts[-1][4])]
    print('observed',len(parts),'stages. Full series incl. switches',columns)
    for title,values in [('GL',all_g),('Surface',full)]:print(title,stats(values))
    for i,name in [(7,'preparation'),(8,'ready'),(9,'transitionMax')]:
        vals=sorted(r[i] for r in rows)
        print(name,'p50 p95 max',*(percentile(vals,p) for p in (.5,.95,1)))
    return rows

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial')
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--quality',type=int,default=2,choices=(0,1,2))
    parser.add_argument('--span',type=int,default=3000)
    parser.add_argument('--jobs',type=int,default=2,choices=(0,1,2,3))
    parser.add_argument('--duty',type=int,default=85)
    parser.add_argument('--sequence')
    parser.add_argument('--ticker',choices=('separate','main'))
    parser.add_argument('--uiDelay',type=int,choices=range(0,53))
    parser.add_argument('--palette',choices=('on','off'))
    parser.add_argument('--blocks',type=int,choices=(0,1,2,3,4))
    parser.add_argument('--replay',action='store_true')
    args=parser.parse_args()
    seq=[int(s) for s in args.sequence.split(',')] if args.sequence else None
    if seq is not None:
        assert all(0<=n<12 for n in seq) and len(seq)<=90
        args.sequence=','.join(map(str,seq))
    args.length=len(seq) if seq else 18
    assert 0<=args.duty<=100 and 420<=args.span<=12000
    if not args.replay:capture(args)
    analyze(args.out)
