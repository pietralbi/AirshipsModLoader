"""Build and run the AML examples without a game installation."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

src = Path(__file__).resolve().parent
release = src.parent
if not (release / "aml-loader.jar").is_file():
    release = release / "out"
jdk = Path(os.environ["JAVA_HOME"]) / "bin"
java = os.getenv("AML_JAVA", str(jdk / "java"))
loader = release / "aml-loader.jar"
api = release / "aml-api.jar"
if not api.exists():
    api = loader  # The extracted player ZIP includes the public API in its agent.


def compile_to(source, dest, *dependencies):
    dest.mkdir(exist_ok=True)
    cp = os.pathsep.join(map(str, dependencies or [dest]))
    subprocess.run([jdk / "javac", "--release", "8", "-g:none", "-Xlint:-options",
                    "-cp", cp, "-d", dest, source], check=True)


def mod(name, source, *dependencies, resources=None):
    classes = home / name
    compile_to(source, classes, api, *dependencies)
    jar = mods / (name + ".jar")
    with ZipFile(jar, "w") as out:
        out.write(source.with_name("aml.properties"), "aml.properties")
        for path in classes.rglob("*.class"):
            out.write(path, path.relative_to(classes).as_posix())
        for path, data in (resources or {}).items():
            out.writestr(path, data)
    return jar


def run(label, target, expected, messages):
    # A separate agent home per run prevents stale log matches.
    folder = home / label
    shutil.copytree(mods, folder / "mods")
    shutil.copy(loader, folder)
    (folder / "aml.properties").write_text("level=FINE\n", encoding="ascii")
    result = subprocess.run([java, "-Xverify:all", "-javaagent:aml-loader.jar",
                             "-cp", target, "demo.Target"], cwd=folder, check=True,
                            stdout=subprocess.PIPE, text=True)
    log = (folder / "logs/aml-0.log").read_text(errors="replace")
    try:
        index = 0
        for message in messages:
            index = log.index(message, index) + len(message)
    except ValueError:
        raise AssertionError(log) from None
    if result.stdout.strip() != expected or "SEVERE:" in log:
        raise AssertionError(result.stdout + log)
    print(label, "=>", expected)


with tempfile.TemporaryDirectory() as tmp:
    home = Path(tmp).resolve()
    mods = home / "mods"
    mods.mkdir()
    original = home / "original"
    source = src / "demo/Target.java"
    compile_to(source, original)
    for variant in ("patched", "changed"):
        generated = home / "Target.java"
        generated.write_text(source.read_text().replace('"original"', '"' + variant + '"'))
        compile_to(generated, home / variant)

    mod("hello", src / "Hello.java")
    mod("observe", src / "observe/Observe.java")
    library = mod("atlaslib", src / "atlaslib/Library.java")
    mod("patch", src / "patch/Patch.java", library, resources={
        "example/target.sha256.bin": hashlib.sha256((original / "demo/Target.class").read_bytes()).digest(),
        "example/replacement.bin": (home / "patched/demo/Target.class").read_bytes(),
    })
    common = ["AML 0.1.7 startup", "Loaded atlaslib", "Hello from AML on unknown",
              "Loaded observe", "Loaded patch", "demo/Target loader=", "Observed demo/Target",
              "observe declined demo/Target"]
    run("match", original, "patched", common + ["patch transformed demo/Target"])
    run("mismatch", home / "changed", "changed", common + ["SHA-256 mismatch", "patch declined demo/Target"])
    library.unlink()
    run("missing-library", original, "original", ["Missing or blocked", "observe declined demo/Target"])
