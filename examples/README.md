# Run four AML examples without Airships

Use Python 3.9 or later and a JDK 17 or newer. The JDK compiles with `--release 8`. Set `AML_JAVA` to an actual Java 8 executable to run the examples on Java 8. Otherwise the script runs the JDK's Java. No network access or game archives are needed.

From a source checkout, run `python build.py` first. The runner uses `out/aml-api.jar` at compile time. From an extracted AML 0.1.7 Windows ZIP, skip the build. The runner uses the API classes in the adjacent loader JAR. Run these commands from the folder containing `examples`, adjusting the paths to your installations.

```powershell
$env:JAVA_HOME = 'C:\Tools\jdk-21'
$env:AML_JAVA = 'C:\Tools\jre8\bin\java.exe'
& $env:AML_JAVA -version
python examples/run.py
```

[run.py](run.py) builds disposable JARs in a temporary directory, starts three fresh JVMs with `-Xverify:all` and checks both application output and AML log order. It leaves the installed game and mods untouched. Expected output follows.

```text
match => patched
mismatch => changed
missing-library => original
```

## Follow the class through the hooks

1. [Hello](Hello.java) uses [aml.properties](aml.properties) and the context logger. It reports `unknown` because the test has no game. This is the smallest starting point for a configuration or logging mod.
2. [Atlas Library](atlaslib/Library.java) has a no-op entrypoint and a shared digest helper. The runner compiles the consumer against the library, then installs the two JARs separately. The helper is deliberately small so the example needs no external libraries.
3. [Observe](observe/Observe.java) registers the internal name `demo/Target`. Returning `null` leaves the class intact for the next hook.
4. [Patch](patch/Patch.java) declares `requires=atlaslib,observe` in its [descriptor](patch/aml.properties). The library supplies code. The observer dependency enforces the demonstration order. If observation were optional, use `requires=atlaslib` and `optional=observe` instead.

The runner compiles [Target](demo/Target.java) in three forms. It pins the digest of the original **at build time**, packs the replacement as a binary resource and puts only the selected input on the application class path. Matching bytes allow the replacement. Changed bytes produce a warning and a safe decline. Removing the library blocks Patch before initialization while Hello and Observe still run.

## Adapt the examples

Use a distinct mod ID and package, and put one descriptor at each JAR root. Ship only your classes and resources. Keep the example target and replacement out of real mods. For a game patch, validate a known supported build independently and compare the actual incoming bytes before editing. Computing the expected digest from the current input would accept every build. Never ship game classes.

The [developer guide](../docs/developers.md) covers settings, dependency rules, the log messages and class-loader timing. The [test record](../docs/testing.md) shows a real Steam launch with Module Grid.
