"""Offline release build. Requires Python 3.9+ and JDK 17+."""
from pathlib import Path
import os, subprocess, hashlib, zipfile, tempfile, shutil

ROOT = Path(__file__).resolve().parent
OUT = ROOT / 'out'
VERSION = '0.1.4'
JDK = os.environ.get('JAVA_HOME')
def tool(name):
    return str(Path(JDK)/'bin'/name) if JDK else name

def archive(path, files):
    with zipfile.ZipFile(path, 'w') as z:
        for name, data in sorted(files.items()):
            entry = zipfile.ZipInfo(name)
            entry.create_system = 0
            z.writestr(entry, data, compress_type=zipfile.ZIP_DEFLATED)
    path.with_name(path.name+'.sha256').write_bytes(hashlib.sha256(path.read_bytes()).hexdigest().encode())

def compile_jar(path, sources, extras, cp=None):
    with tempfile.TemporaryDirectory() as d:
        subprocess.run([tool('javac'),'--release','8','-encoding','UTF-8','-g:none','-Xlint:-options','-d',d,
                        '-cp',str(cp or d),*sorted(map(str,sources))],check=True)
        files={p.relative_to(d).as_posix():p.read_bytes() for p in Path(d).rglob('*.class')}
        archive(path,{**files,**extras})

def example(api, dest):
    compile_jar(dest,[ROOT/'examples/Hello.java'],{'aml.properties':(ROOT/'examples/aml.properties').read_bytes().replace(b'\r\n',b'\n')},api)

def build():
    OUT.mkdir(exist_ok=True)
    api=OUT/'aml-api.jar'
    compile_jar(api,(ROOT/'src/aml/api').glob('*.java'),{})
    compile_jar(OUT/'aml-loader.jar',(ROOT/'src').rglob('*.java'),
                {'META-INF/MANIFEST.MF':b'Manifest-Version: 1.0\r\nPremain-Class: aml.Loader\r\nImplementation-Version: 0.1.4\r\n\r\n'})
    example(api,OUT/'hello.jar')
    icons={'icons/'+p.name:p.read_bytes() for p in (ROOT/'docs/images/icons').glob('aml-*.png')}
    compile_jar(OUT/'aml-manager.jar',[ROOT/'installer/Manager.java', ROOT/'installer/ModImport.java', ROOT/'src/aml/Mod.java', ROOT/'src/aml/LoadOrder.java', ROOT/'src/aml/Plan.java'],
                {**icons, 'META-INF/MANIFEST.MF':b'Manifest-Version: 1.0\r\nMain-Class: Manager\r\n\r\n'})
    files={p.name:p.read_bytes().replace(b'\r\n',b'\n') for p in (ROOT/'installer').iterdir() if p.suffix in ('.ps1','.cmd')}
    files['GameManager.txt']=files.pop('GameManager.cmd')
    files.update({p.name:p.read_bytes() for p in OUT.glob('aml-*.jar*') if not p.name.startswith('aml-api')})
    for f in ('README.md','LICENSE','CHANGELOG.md','CONTRIBUTING.md',
              'examples/Hello.java','examples/aml.properties'):
        files[f]=(ROOT/f).read_bytes().replace(b'\r\n',b'\n')
    for p in (ROOT/'docs').rglob('*'):
        if p.suffix in ('.md','.png','.ico'):
            data=p.read_bytes()
            files[p.relative_to(ROOT).as_posix()]=data if p.suffix!='.md' else data.replace(b'\r\n',b'\n')
    archive(OUT/f'AML-{VERSION}-windows.zip',files)

if __name__=='__main__':
    build()
