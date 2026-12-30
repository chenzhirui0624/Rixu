"""Validate the already signed APK and stage a public GitHub Release, never any credentials."""
from pathlib import Path
import argparse, hashlib, json, os, re, shutil, subprocess, tempfile

ROOT = Path(__file__).resolve().parents[1]
CERT = '8bea00961c4032e144d1c8ded419ad83c3ef126e5dd3ff987f8d444d84281398'
APP = 'cn.rixu.daily'

def check(ok, message):
    if not ok:
        raise SystemExit(message)

def run(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True)

def digest(filename):
    h = hashlib.sha256()
    with open(filename, 'rb') as f:
        for chunk in iter(lambda: f.read(1048576), b''):
            h.update(chunk)
    return h.hexdigest()

def version(config):
    return (re.search(r'versionName\s+"([0-9]+\.[0-9]+\.[0-9]+)"',config)[1],
            int(re.search(r'versionCode\s+([0-9]+)',config)[1]))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    parser.add_argument('--speech', type=Path)
    parser.add_argument('--bundle', action='store_true',help='prepare a single local source commit for the optional import workflow')
    args = parser.parse_args()
    name,code = version((ROOT/'app/build.gradle').read_text())
    check(args.apk.is_file(), '找不到签名 APK')
    path = args.apk.resolve()
    sdk = Path(os.getenv('ANDROID_HOME') or os.getenv('ANDROID_SDK_ROOT') or str(Path.home()/'Library/Android/sdk'))
    tools = sdk/'build-tools/35.0.0'
    cert = run(tools/'apksigner','verify','--print-certs',path)
    check(re.findall(r'certificate SHA-256 digest: ([0-9a-f]+)',cert)==[CERT], '签名不匹配')
    info = run(tools/'aapt2','dump','badging',path)
    check(f"name='{APP}' versionCode='{code}' versionName='{name}'" in info, '包名或版本不匹配')
    check('application-debuggable' not in info,'不能发布调试版')
    run(tools/'zipalign','-c','-P','16','4',path)
    check(not run('git','status','--porcelain','--untracked-files=normal').strip(),'请先提交源码并检查仓库状态')
    check(run('git','branch','--show-current').strip()=='main','请从 main 准备发版')
    old=run('git','tag','--list','v*','--sort=-v:refname').splitlines()
    if old:
        previous,old_code=version(run('git','show',old[0]+':app/build.gradle'))
        check(code>old_code and tuple(map(int,name.split('.')))>tuple(map(int,previous.split('.'))),'请递增 versionCode 和 versionName')
    src={'Rixu.apk':path,'LICENSE.md':ROOT/'LICENSE.md','NOTICE.md':ROOT/'NOTICE.md'}
    if args.speech:
        meta=json.loads((ROOT/'app/src/main/assets/voice.json').read_text())
        check(digest(args.speech)==meta['sha'], '扩展包和当前源码不匹配')
        src['Rixu-Speech-'+str(meta['version'])+'.rxv']=args.speech
    if args.bundle:
        check(run('git','rev-parse','HEAD^')==run('git','rev-parse','origin/main'),'导入模式只接受基于 origin/main 的一个提交')
        run('git','diff','--exit-code','origin/main','HEAD','--','.github')
    base=ROOT/'release-artifacts'
    base.mkdir(exist_ok=True)
    out=base/('v'+name)
    check(not out.exists(),'输出目录已存在，请保留旧文件并将旧目录移出后重试')
    with tempfile.TemporaryDirectory(dir=base) as d:
        tmp=Path(d)
        for file,data in src.items():
            shutil.copyfile(data,tmp/file)
        sums=''.join(f'{digest(tmp/file)}  {file}\n' for file in src)
        (tmp/'SHA256SUMS.txt').write_text(sums)
        if args.bundle:
            b=tmp/'Rixu-source.bundle'
            run('git','bundle','create',b,'refs/heads/main','^origin/main')
            run('git','bundle','verify',b)
            print('临时导入包 SHA-256',digest(b))
        tmp.rename(out)
    print('v'+name,run('git','rev-parse','HEAD').strip(),out)
    print(sums)

if __name__=='__main__':
    main()
