from pathlib import Path
import tempfile, subprocess, sys, shutil, zipfile
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from build import ROOT, OUT, tool, compile_jar, archive

with tempfile.TemporaryDirectory() as tmp:
    home=Path(tmp)
    mods=home/'mods'
    mods.mkdir()
    loader=home/'aml-loader.jar'
    shutil.copy(OUT/loader.name,loader)
    fixture=home/'fixture.jar'
    compile_jar(fixture,[ROOT/'tests/Fixture.java'],{},OUT/'aml-api.jar')
    def mod(name, extra='', ident=None, source='hello.jar'):
        with zipfile.ZipFile(OUT/source) as jar:
            data={n:jar.read(n) for n in jar.namelist()}
        data['aml.properties']=data['aml.properties'].replace(b'id=hello',b'id='+(ident or name).encode())+b'\n'+extra.encode()
        archive(mods/(name+'.jar'),data)
    def run(expected='XYZ'):
        subprocess.run([tool('java'),'-Xverify:all','-javaagent:'+str(loader),'-cp',str(fixture),'fixture.Fixture',expected],
                       cwd=home,check=True)
    for id in ('broken','patch','second'):
        entryname='fixture/'+id.capitalize()
        # compile distinct entrypoint classes to avoid intentional shared class path collisions
        src=home/(id.capitalize()+'.java')
        code=(ROOT/'tests/Fixture.java').read_text().replace('Fixture',id.capitalize())
        if id=='second':
            code=code[:code.index('        for(int i=')]+'        return null;\n    }\n}\n'
        src.write_text(code)
        compile_jar(mods/(id+'.jar'),[src],{'aml.properties':(
            'id='+id+'\napi=0.1\nname=Patch\nversion=1.0.0\nentrypoint=fixture.'+id.capitalize()).encode()},OUT/'aml-api.jar')
    mod('zulu')
    alpha=home/'Alpha.java'
    alpha.write_text((ROOT/'examples/Hello.java').read_text().replace('Hello','Alpha'))
    compile_jar(mods/'alpha.jar',[alpha],{'aml.properties':b'id=alpha\nname=Alpha\napi=0.1\nversion=1.0.0\nentrypoint=example.Alpha\nrequires=zulu'},OUT/'aml-api.jar')
    mod('missing','requires=absent')
    mod('cyclea','requires=cycleb')
    mod('cycleb','requires=cyclea')
    mod('invalid','api=9.9')
    mod('mismatch','games=1.0')
    mod('dup')
    mod('dupb',ident='dup')
    mod('left','conflicts=right')
    mod('right')
    (mods/'bad.jar').write_bytes(b'invalid')
    run('AYZ')
    log=(home/'logs/aml-0.log').read_text()
    for msg in ['Loaded patch','Failed broken','Missing or blocked','cycle','Duplicate ID','incompatible api',
                'Game mismatch','Skipping bad.jar','Declared conflict','patch transformed fixture/Target']:
        assert msg in log,(msg,log)
    assert log.index('Loaded zulu')<log.index('Loaded alpha')
    assert 'broken transformed' not in log
    report=(home/'last-load.properties').read_text()
    assert 'failure.broken=' in report and 'order.patch=1' in report and 'order.broken=' not in report, report
    assert 'overlap.patch=second (fixture/Target)' in report and 'overlap.second=patch (fixture/Target)' in report
    assert 'order.left=' not in report and 'order.missing=' not in report
    assert log.index('Loaded patch') < log.index('Loaded zulu')
    (home/'load-order.txt').write_text('alpha\nmissing-id\nzulu\nzulu\npatch\n')
    run('AYZ')
    latest=(home/'logs/aml-0.log').read_text()[len(log):]
    assert latest.index('Loaded zulu') < latest.index('Loaded alpha') < latest.index('Loaded patch'), latest
    (home/'aml.properties').write_text('mod.patch=false\n')
    run()
    (home/'aml.properties').write_text('enabled=false\n')
    run()
    (home/'aml.properties').unlink()
    (home/'safe-mode').touch()
    run()
    print('Synthetic AML tests passed')
