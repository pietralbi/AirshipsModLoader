# Write an AML mod

**Target** Java 8 bytecode · **API** `0.1` · **Loader** `0.1.7`

AML owns the startup agent, discovery, dependency checks and hook dispatch. A mod supplies a descriptor, an entrypoint and any code it needs. A mod that only logs or reads configuration needs no transformer.

## 1. Build the example

Use a JDK with `--release 8` support. The project targets Java 8 using a newer JDK. CI uses JDK 21. The game's Java 8 runtime is enough to play but doesn't supply the development toolchain.

From the repository root, run `python build.py` to generate `out/aml-api.jar` and `out/hello.jar`. Alternatively use the matching API artifact and the included [example sources](../examples/Hello.java). The following PowerShell commands build the example independently. Set `JAVA_HOME` to your JDK and place the API at `out/aml-api.jar`.

```powershell
New-Item -ItemType Directory -Force out/example-classes | Out-Null
& "$env:JAVA_HOME\bin\javac.exe" --release 8 -encoding UTF-8 -cp out/aml-api.jar -d out/example-classes examples/Hello.java
& "$env:JAVA_HOME\bin\jar.exe" cf out/hello-manual.jar -C examples aml.properties -C out/example-classes example
& "$env:JAVA_HOME\bin\jar.exe" tf out/hello-manual.jar
Get-FileHash -Algorithm SHA256 -LiteralPath out/hello-manual.jar
```

You should see `aml.properties` and `example/Hello.class`. A generated `META-INF/MANIFEST.MF` and directory entries are normal. The descriptor must be at the archive root.

1. With Airships closed, choose **Install Mod…** in AML.cmd and select `hello-manual.jar`. Install only one copy of ID `hello`.
2. Check **Ready**, then launch Airships through Steam. The example changes no game UI.
3. Open **Last launch** and look for `hello`. In **Logs**, search `aml-0.log` for `Hello from AML on`. The suffix is the recognized game version or `unknown`.
4. Uncheck the mod or select **Remove mod** when finished.

A developer can test this example without starting the game. Use a disposable directory with only the trusted loader and example, and a Java runtime that supports instrumentation.

```powershell
$smoke = New-Item -ItemType Directory -Path "out/smoke-$([guid]::NewGuid())"
New-Item -ItemType Directory -Path "$smoke/mods" | Out-Null
Copy-Item out/aml-loader.jar $smoke.FullName
Copy-Item out/hello-manual.jar "$smoke/mods"
Push-Location $smoke.FullName
try {
    & "$env:JAVA_HOME\bin\java.exe" "-javaagent:aml-loader.jar" -version
    Select-String -Path logs/aml-0.log -SimpleMatch "Hello from AML on unknown"
} finally { Pop-Location }
```

The result is `unknown` because this test deliberately has no game archives. It verifies discovery and initialization only.

## 2. Describe the mod

[examples/aml.properties](../examples/aml.properties) is the smallest working starting point in the repository.

```properties
id=hello
name=Hello Airships
version=1.0.0
api=0.1
entrypoint=example.Hello
description=Writes a greeting to the AML log.
```

Use UTF-8 Java properties without a byte order mark, at most 16 KiB, with one value per key. A blank list means no entries. Separate list items with commas and no spaces.

| Key | Required | Format and effect |
| --- | --- | --- |
| `id` | Yes | `[a-z][a-z0-9_-]{0,62}`. Stable across releases. Used for settings, updates, ordering and dependencies. Avoid Windows device names such as `con` and `aux`. |
| `name` | Yes | Display name. Start with a non-whitespace character. |
| `version` | Yes | Three numeric components, e.g. `1.0.0`. No suffix or range syntax. |
| `api` | Yes | Exactly `0.1`, independent of the loader patch release. |
| `entrypoint` | Yes | Qualified binary class name, e.g. `org.example.airships.Hello`. Its class file must exist in the same JAR. |
| `description` | No | Short summary for the manager tooltip. |
| `games` | No | Exact dotted versions, e.g. `1.2.15.3`. Omit for a version-independent mod. |
| `requires` | No | Required IDs. Every one must initialize successfully first. |
| `optional` | No | Prefer loading after the listed IDs when available. They may be absent or fail. |
| `conflicts` | No | Declaring a conflict on one side excludes both active mods. |
| `author`, `url` | No | Informational only. AML does not fetch URLs or use them for updates. |

Dependencies are ID-based. AML does not download prerequisites, solve version ranges or guarantee library compatibility. Use a recognizable namespace for your ID and Java packages.

## 3. Implement the public API

Only `aml.api` is the public mod contract. Compile against `aml-api.jar` and keep it out of your release. The loader supplies those classes at runtime.

```java
public interface AirshipsMod {
    void initialize(ModContext context) throws Exception;
}

public interface ModContext {
    String id();
    String gameVersion();
    java.nio.file.Path configDirectory();
    java.util.logging.Logger logger();
    void register(String internalClassName,
                  java.lang.instrument.ClassFileTransformer transformer);
}
```

The declarations above summarize two separate interfaces. Your entrypoint is a public, concrete implementation of `AirshipsMod` with a public no-argument constructor.

| Member | Contract |
| --- | --- |
| `initialize(context)` | Called during agent startup before game main. Validate prerequisites, load settings and register hooks here. Throwing skips the mod's staged hooks and blocks required dependents. |
| `id()` | Returns the descriptor ID. |
| `gameVersion()` | Returns the version inferred from the game's main class hash or `unknown`. This is a hint, not proof that your target classes match. |
| `configDirectory()` | Returns the existing per-mod directory `AML/config/<id>/`. Store user files there. No automatic serialization or migration is provided. |
| `logger()` | Returns a Java logger named `aml.<id>`. Use `info` for useful events, `fine` for diagnostics and `warning` for recoverable problems. |
| `register(target, transformer)` | Stage a hook for an exact JVM internal class name. Register once per target per mod during initialization. A transformer can serve several different targets. No raw Instrumentation handle is exposed. |

Keep initialization short. An exception cannot undo static initializers, background threads, file writes or other side effects. AML runs in the game JVM with the player's permissions.

### Settings example

Inside `initialize`, use the context path and close streams. This snippet assumes imports from `java.nio.file`, `java.io` and `java.util`.

```java
Path file = context.configDirectory().resolve("settings.properties");
Properties options = new Properties();
if (Files.isRegularFile(file)) {
    try (InputStream input = Files.newInputStream(file)) {
        options.load(input);
    }
}
boolean showPrices = Boolean.parseBoolean(options.getProperty("showPrices", "true"));
context.logger().fine("Show prices = " + showPrices);
```

Choose defaults for missing files, validate values and write updates through a temporary file in the same directory. Keep the ID stable or document how users can migrate their settings.

## 4. Register a transformer

The [observer](../examples/observe/Observe.java) registers `demo/Target` and returns `null` after logging the input length. The [patch](../examples/patch/Patch.java) checks the incoming bytes against a SHA-256 digest and replaces only the matching synthetic class. Its [descriptor](../examples/patch/aml.properties) requires both the observer and [library](../examples/atlaslib/Library.java), so the observation always happens first. Run the [three example scenarios](../examples/README.md) to see the log outcomes without installing a mod.

For a real mod, register the JVM internal name, such as `com/zarkonnen/airships/EditPalettePanel`. Use slashes with no leading slash or `.class` suffix. Keep the mod’s own package distinct. The synthetic replacement demonstrates the API contract. A game mod should patch the supplied bytes in memory and ship only its own code.

AML registers its dispatcher after initialization. **Do not force-load targets during initialization**, including through class literals, reflective lookups or static fields. A class loaded too early can miss the hook. To check a known build, read class resources as streams, verify the expected hashes and recheck the actual input during transformation.

1. Hooks for a class run in successful initialization order. Each receives a copy of the preceding result.
2. Return `null` to leave the current bytes unchanged. Return a complete JVM class file to replace them. Use a tested bytecode library when appropriate.
3. If a hook throws or returns an obviously malformed class, AML logs the error and retains the preceding bytes. The JVM can still reject structurally invalid output later.
4. **Last overlap** means multiple mods registered hooks on one target. It does not establish that both rewrote it or that a conflict occurred. Test alone, together and in both orders.

AML checks magic, major version, constant pool framing, target name and outer field, method and attribute lengths. It skips attribute contents, including code. It cannot verify instructions, stack maps, linkage or semantics. A later JVM rejection cannot roll back to earlier bytes. Test with Java 8 and `-Xverify:all`. For version-sensitive patches check the SHA-256 of the incoming bytes or match expected method descriptors and instructions. Earlier patches can change those bytes. With `strict=true` (default), unknown builds fail explicit `games` constraints. With `strict=false` mismatches warn and the mod decides whether to proceed.

AML appends available A/B archives from the working directory and eligible mod JARs to the system loader. A parent-first Packr child can see parent definitions. The parent cannot look up child-only helpers, and classes with identical names in distinct defining loaders have separate identities. Immediately before dispatcher registration AML checks loaded names across loaders and warns per missed hook. It cannot repair existing definitions and concurrent loads can race the snapshot. Another loader may still define that name later.

### Read the log

Set `level=FINE` in the loader's `AML/aml.properties`, restart and trigger the feature. Open `AML/logs/aml-0.log` and find the latest startup banner. Restore the earlier level afterwards. The descriptor inside a mod JAR has a different purpose.

| Log entry | Meaning and next check |
| --- | --- |
| `Loaded patch` | Initialization succeeded. The target may still be unloaded. |
| `patch registered demo/Target` | FINE confirms the hook was committed. Check spelling and trigger the feature. |
| `patch missed demo/Target already loaded` | A definition existed before dispatch. Remove early class references, including those in other initializers, and restart. |
| `demo/Target loader=… source=…` | FINE identifies the defining loader and source on a natural load. Compare archives and loader identities within one process. A missing source can be legitimate. |
| `observe declined demo/Target` | The hook returned null. This is expected for an observer. For a guarded patch, inspect the mod’s warning immediately above it. |
| `patch transformed demo/Target` | AML accepted the returned class. Verify behavior in the application as well. |
| `patch failed on demo/Target` | Read the exception. The next hook gets the previous accepted result. |

**Worked conflict.** The Module Grid regression fixture changes just the source filename in `EditMode$1`. The class still verifies, but the fingerprint changes. Module Grid logs the expected and received hashes and declines that target. The earlier edit survives and `EditInfoPanel` still transforms. If two patches require the original bytes, changing their order alone cannot make both succeed.

### Library choices

A mod can bundle Java 8 compatible ASM or another library. AML needs neither. Bundling simplifies installation and lets you choose versions at the cost of larger downloads. Avoid duplicate class names. Relocate bundled libraries to private packages. AML rejects a JAR manifest with `Class-Path`. Use locally installed game archives only as compile-time inputs when necessary. Do not redistribute proprietary classes, assets or decompiled sources.

Alternatively install a shared library as a regular mod JAR with its classes and a no-op entrypoint. This saves duplication but requires coordinated updates.

```properties
id=atlaslib
name=Atlas Library
version=1.0.0
api=0.1
entrypoint=org.example.atlas.Library
```

```java
package org.example.atlas;
public final class Library implements aml.api.AirshipsMod {
    public void initialize(aml.api.ModContext context) {}
}
```

Compile consumers against that JAR and add `requires=atlaslib` to each consumer descriptor. The library initializes first and its public classes are visible through the system loader. Missing, disabled or failed libraries block dependents. An appended JAR stays searchable even after initialization failure. AML checks entrypoint origin but does no general duplicate class scan. The first matching definition normally wins, which can cause linkage errors. Use distinct package names and IDs for incompatible major versions. A bare library JAR without AML metadata cannot serve as a required mod.

## 5. Understand order and failures

AML scans regular `*.jar` files in the mod directory. Disabled `.jar.off` files are skipped. Invalid metadata, duplicate active IDs, strict game mismatches and declared conflicts exclude candidates. Required cycles block participants and their dependents.

Among mods whose required dependencies have been considered, AML prefers those whose optional dependencies have also been considered. Saved order breaks ties, followed by lexical ID order. A required mod must have succeeded for its dependents to initialize. A failed optional mod does not block them.

For example, if `overlay` requires `library`, moving `overlay` before `library` cannot make it load first. If `library` fails to initialize, neither appears among successful loads. The manager previews metadata without executing entrypoints. Use **Last launch** and the log for actual outcomes.

### Worked example of automatic order

These are ordering fields from four separate `aml.properties` descriptors. Keep the other required fields from the example mod in each JAR.

| id | requires | optional |
| --- | --- | --- |
| `atlas` | `library` | |
| `badges` | | `library` |
| `colors` | | |
| `library` | | |

With no `load-order.txt`, AML picks `colors` before `library` by lexical ID. It defers `badges` because its optional dependency is pending. After `library`, both remaining mods are ready, so `atlas` precedes `badges`. AML reevaluates candidates after each pick. If all eligible candidates are waiting on optional dependencies, AML breaks the tie anyway to avoid a deadlock.

With a saved preference of `library`, `badges`, `atlas`, `colors`, AML can follow that exact order. Confirming **Automatic Order** removes the preference and restores `colors → library → atlas → badges` for this set of mods.

## 6. Package and distribute

Ship one mod JAR with its descriptor and all necessary compiled classes. A ZIP can wrap multiple independent mod JARs. The user picks one at a time. Loose files beside them are ignored. Put default resources inside the JAR and copy mutable settings to the context directory on first use.

For a migration from a standalone agent, move `premain` checks to `initialize`, register targets with the context and remove the former agent argument before enabling the AML version. Test settings migration separately. Do not ship a second injection mechanism.

Publish a SHA-256 checksum through a trusted channel, the required API and game versions, dependency IDs and known overlaps. Check the [file maps](files.md) and [contributor instructions](../CONTRIBUTING.md) for release artifacts and automated checks.
