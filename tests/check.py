from pathlib import Path
import os, tempfile, subprocess, sys, shutil, zipfile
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
        subprocess.run([os.getenv('AML_JAVA',tool('java')),'-Xverify:all','-javaagent:'+str(loader),'-cp',str(fixture),'fixture.Fixture',expected],
                       cwd=home,check=True)
    previous=None
    for id in ('broken','patch','second','third','fourth','fifth','sixth'):
        src=home/(id.capitalize()+'.java')
        src.write_text((ROOT/'tests/Fixture.java').read_text().replace('Fixture',id.capitalize()))
        descriptor=f'id={id}\napi=0.1\nname=Patch\nversion=1.0.0\nentrypoint=fixture.{id.capitalize()}'
        if previous:
            descriptor+='\nrequires='+previous
        if id!='broken':
            previous=id
        compile_jar(mods/(id+'.jar'),[src],{'aml.properties':descriptor.encode()},OUT/'aml-api.jar')
    # Library and consumer both ship a differently implemented Duplicate.
    library=home/'Library.java'
    library.write_text('package example; public class Library implements aml.api.AirshipsMod {'
                       'public void initialize(aml.api.ModContext ctx) {} '
                       'public static String value(){return Duplicate.value();}}'
                       'class Duplicate {static String value(){return "first";}}')
    compile_jar(mods/'zulu.jar',[library],{'aml.properties':b'id=zulu\nname=Library\napi=0.1\nversion=1.0.0\nentrypoint=example.Library'},OUT/'aml-api.jar')
    alpha=home/'Alpha.java'
    alpha.write_text((ROOT/'examples/Hello.java').read_text().replace('Hello','Alpha')
        .replace('context.logger()', 'if (!Library.value().equals("first") || !Duplicate.value().equals("first")) throw new AssertionError(); context.logger()')
        +'class Duplicate {static String value(){return "second";}}')
    compile_jar(mods/'alpha.jar',[alpha],{'aml.properties':b'id=alpha\nname=Alpha\napi=0.1\nversion=1.0.0\nentrypoint=example.Alpha\nrequires=zulu'},os.pathsep.join(map(str,[OUT/'aml-api.jar',mods/'zulu.jar'])))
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
    (home/'aml.properties').write_text('level=FINE\n')
    run('ABZ')
    log=(home/'logs/aml-0.log').read_text()
    for msg in ['Loaded patch','Failed broken','Missing or blocked','cycle','Duplicate ID','incompatible api',
                'Game mismatch','Skipping bad.jar','Declared conflict','patch transformed fixture/Target']:
        assert msg in log,(msg,log)
    outcomes=['patch transformed','second declined','third failed on','fourth failed on','fifth failed on','sixth transformed']
    offsets=[log.index(msg+' fixture/Target') for msg in outcomes]
    assert offsets==sorted(offsets)
    assert 'second missed fixture/Early' in log and 'fixture/Target loader=' in log and 'source=file:' in log
    assert 'Game fingerprint: unknown' in log and 'Loaded mismatch' not in log
    assert log.index('Loaded zulu')<log.index('Loaded alpha')
    assert 'broken transformed' not in log
    report=(home/'last-load.properties').read_text()
    assert 'failure.broken=' in report and 'order.patch=1' in report and 'order.broken=' not in report, report
    assert 'overlap.patch=' in report and 'overlap.second=' in report and 'patch (fixture/Target)' in report
    assert 'order.left=' not in report and 'order.missing=' not in report
    assert log.index('Loaded patch') < log.index('Loaded zulu')
    (home/'load-order.txt').write_text('alpha\nmissing-id\nzulu\nzulu\npatch\n')
    run('ABZ')
    latest=(home/'logs/aml-0.log').read_text()[len(log):]
    assert latest.index('Loaded zulu') < latest.index('Loaded alpha') < latest.index('Loaded patch'), latest
    (home/'aml.properties').write_text('strict=false\nmod.zulu=false\n')
    run('ABZ')
    report=(home/'last-load.properties').read_text()
    assert 'order.mismatch=' in report and 'order.alpha=' not in report
    (home/'aml.properties').write_text('mod.patch=false\n')
    run()
    (home/'aml.properties').write_text('enabled=false\n')
    run()
    (home/'aml.properties').unlink()
    (home/'safe-mode').touch()
    run()
    print('Synthetic AML tests passed')
