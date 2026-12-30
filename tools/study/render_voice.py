"""Regenerate only the two voice sets referenced by report/voices.json.
Usage: render_voice.py core | community. Put Kokoro and voices.bin in RX_VOICE_DIR.
Uses independent directories so that the speakers in a dialogue never collide with a cached single sentence.
"""
from pathlib import Path
import hashlib,json,time,sys,os,re
import numpy as np
import kokoro_onnx as k,onnxruntime as ort
import soundfile as sf
import subprocess as sp,imageio_ffmpeg
from concurrent.futures import ThreadPoolExecutor
if len(sys.argv)!=2 or sys.argv[1] not in ("core","community"):sys.exit("render_voice.py core | community")
professional=sys.argv[1]=="core"
audio=Path("speechPro" if professional else "speech")
audio.mkdir(exist_ok=True)
assets=Path(os.environ.get('RX_VOICE_DIR','../downloads'))
ffmpeg=imageio_ffmpeg.get_ffmpeg_exe()
from voices import digest
def jobs():
 for group,text,key,org,role in json.loads(Path("report/voices.json").read_text()):
    if bool(org)!=professional:continue
    assert digest(text)==key
    idx=role if org else int(key[-1],16)%2
    assert idx in [0,1]
    yield text,key,["af_heart","am_michael"][idx],(.942 if org else .965)
def encode(data,name,rate):
 target=audio/(name+'.ogg')
 raw=data.astype('<f4').tobytes()
 frame=sp.run([ffmpeg,'-v','error','-f','f32le','-ar',str(rate),'-ac','1','-i','pipe:0','-c:a','libopus','-b:a','18k',
    '-vbr','constrained','-application','voip','-frame_duration','40','-f','ogg','pipe:1'],input=raw,stdout=sp.PIPE,check=True).stdout
 out,r=sf.read(__import__('io').BytesIO(frame),dtype='float32')
 assert abs(len(out)/r-len(data)/rate)<.086 and np.max(np.abs(out))>.09 and np.isfinite(out).all()
 tmp=target.with_suffix('.tmp')
 tmp.write_bytes(frame);tmp.replace(target)
 return len(frame)
def synth():
 items=list(jobs())
 op=ort.SessionOptions();op.intra_op_num_threads=int(os.getenv('RX_THREADS','3'));op.inter_op_num_threads=1
 op.add_session_config_entry('session.intra_op.allow_spinning','0')
 session=ort.InferenceSession(str(assets/"kokoro.onnx"),providers=["CPUExecutionProvider"],sess_options=op)
 engine=k.Kokoro.from_session(session,str(assets/"voices.bin"))
 start=time.monotonic();failed=[];seconds=0.;sent=0;nbytes=0;last=None
 print('queue',len(items),flush=True)
 with ThreadPoolExecutor(1) as pool:
    for ix,(text,name,v,speed) in enumerate(items):
        if (audio/(name+'.ogg')).exists():continue
        flac=audio/(name+'.flac')
        try:
            if flac.exists():data,rate=sf.read(flac,dtype='float32')
            else:
                data,rate=engine.create(text,voice=v,speed=speed,lang='en-us',trim=True)
                assert np.isfinite(data).all() and np.max(abs(data))>.005 and rate*.32<len(data)<rate*18,text
                data=np.pad(data*(.815/np.max(abs(data))),(int(rate*.09),int(rate*.14)))
                sf.write(flac,data,rate,subtype='PCM_16')
        except Exception as e:
            print('bad',ix,name,repr(e)[:90],flush=True);failed.append(ix);continue
        seconds+=len(data)/rate;sent+=1
        if last:nbytes+=last.result()
        last=pool.submit(encode,data,name,rate)
        if sent%250==0 or sent==8:print('at',ix,'rendered',sent,'seconds',round(seconds,2),'MB',round(nbytes/1e6,3),'wall',round(time.monotonic()-start,2),flush=True)
 if last:nbytes+=last.result()
 print('end',sent,round(seconds,2),nbytes,round(time.monotonic()-start,2),'fail',failed,flush=True)
 if failed:sys.exit(1)
if __name__=='__main__':synth()

