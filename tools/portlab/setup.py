"""Pin local analysis dependencies; generated/vendor files stay in runtime/."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import subprocess
import sys
import urllib.request

ROOT=Path(__file__).resolve().parents[2]
COMMIT='df358f7dabf63c4b8739c5d610579deb5f6c907a'
LLVM_SHA='f229769f11d6a6edc8ada599c0cda964b7dee6ab1a08c6cf9dd7f513e85b107f'
LLVM_URL='https://github.com/llvm/llvm-project/releases/download/llvmorg-20.1.8/clang%2Bllvm-20.1.8-x86_64-pc-windows-msvc.tar.xz'
LLVM_DIR='clang+llvm-20.1.8-x86_64-pc-windows-msvc'


def sha(path):
    with path.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()


def run(*args, **kwargs):
    return subprocess.run([str(a) for a in args],check=True,**kwargs)


def setup():
    if os.name!='nt' or platform.machine().lower() not in ('amd64','x86_64'):
        raise RuntimeError('This tested bootstrap targets Windows x64')
    tool=ROOT/'runtime/toolchains'
    tool.mkdir(parents=True,exist_ok=True)
    python=ROOT/'runtime/portlab-venv/Scripts/python.exe'
    if not python.exists(): run('uv','venv','--python','3.12',python.parents[1])
    run('uv','pip','install','--python',python,'--link-mode','copy','-r',Path(__file__).with_name('requirements.txt'))
    source=tool/'miasm'
    if not source.exists():
        run('git','init',source)
        run('git','-C',source,'remote','add','origin','https://github.com/cea-sec/miasm.git')
        run('git','-C',source,'fetch','--depth','1','origin',COMMIT)
        run('git','-C',source,'checkout','--detach',COMMIT)
    observed=run('git','-C',source,'rev-parse','HEAD',capture_output=True,text=True).stdout.strip()
    if observed!=COMMIT: raise ValueError('Existing Miasm revision differs; will not replace checkout')
    dirty=run('git','-C',source,'diff','--name-only',capture_output=True,text=True).stdout.strip()
    if dirty: raise ValueError('Miasm tracked source was modified: '+dirty)
    # Only Python lifting/LLVM export is required, not Miasm's native jitter.
    run('uv','pip','install','--python',python,'--link-mode','copy','--no-deps',source)
    archive=tool/'llvm-20.1.8.tar.xz'
    if not archive.exists():
        temp=archive.with_suffix('.download')
        urllib.request.urlretrieve(LLVM_URL,temp)
        if sha(temp)!=LLVM_SHA: raise ValueError('LLVM download hash mismatch')
        temp.replace(archive)
    if sha(archive)!=LLVM_SHA: raise ValueError('LLVM archive hash mismatch')
    linker=tool/LLVM_DIR/'bin/lld-link.exe'
    if not linker.exists():
        run('tar','-xf',archive,'-C',tool,LLVM_DIR+'/bin/lld-link.exe')
    version=run(linker,'--version',capture_output=True,text=True).stdout.strip()
    freeze=run('uv','pip','freeze','--python',python,capture_output=True,text=True).stdout
    manifest=dict(python=str(python),python_version=run(python,'--version',capture_output=True,text=True).stdout.strip(),
                  miasm_commit=COMMIT,llvmlite='0.50.0',llvm_archive_sha256=LLVM_SHA,
                  llvm_url=LLVM_URL,linker_version=version,linker_sha256=sha(linker),packages=freeze.splitlines(),
                  mode='Miasm Python IR lifting + LLVM AOT COFF; Miasm native jitter not required')
    (tool/'portlab-toolchain.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
    print(json.dumps(manifest,indent=2))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--import-sample',type=Path,metavar='FOLDER',help='Import the signed APK and both OBBs')
    args=parser.parse_args()
    if args.import_sample:
        sys.path.insert(0,str(ROOT/'tools'))
        from game_inputs import import_game
        import_game(args.import_sample, ROOT)
    else: setup()
