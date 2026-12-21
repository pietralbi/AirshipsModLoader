# AML file maps

## What the player installs

This example shows the Windows Steam build with the Hello example installed. Your library path may differ. Some directories appear only after a launch or when a feature is used.

```text
Airships Conquer the Skies/
├── Airships.exe                 Original Steam executable
├── Airships.json                Existing Packr configuration
├── asplit-A.zip                 Original game classes
├── asplit-B.zip
├── jre/                         Bundled Java 8
├── lib/                         Game dependencies
├── AML.cmd                      Open the manager or run recovery commands
└── AML/
    ├── aml-loader.jar           Single startup agent
    ├── aml-manager.jar          Standalone Swing interface
    ├── aml-loader.jar.sha256
    ├── aml-manager.jar.sha256
    ├── AML.ps1                  Installer and management operations
    ├── steam.ps1                Steam discovery
    ├── installation.txt         Managed game path, release and loader digest
    ├── README.md                Offline player reference
    ├── LICENSE
    ├── aml.properties           Global settings
    ├── load-order.txt           Optional saved order, one ID per line
    ├── safe-mode                Optional marker that skips all mods
    ├── last-load.properties     Recorded order, failures and overlaps
    ├── mods/
    │   ├── hello.jar            Enabled candidate
    │   └── other.jar.off        Disabled candidate
    ├── config/
    │   └── hello/               Writable directory owned by the mod
    ├── logs/
    │   └── aml-0.log            Current log, with rotating siblings
    └── backups/
        └── <unique-id>.json     Previous launcher settings
```

**Three different files serve different purposes.**

| Location | Purpose | Who edits it |
| --- | --- | --- |
| `AML/aml.properties` | Global loader switches and logging | Player |
| `aml.properties` inside a mod JAR | ID, entrypoint, API and compatibility declarations | Mod author at build time |
| `AML/config/<id>/` | Mod preferences in the format chosen by its author | Mod or player |

The installer adds one absolute `-javaagent` entry to the existing `vmArgs` array. It leaves the original game archives and official data-mod locations intact. Backups preserve the configuration before changes. Uninstall removes AML's argument from the current file instead of restoring an old copy.

## What the mod author ships

```text
hello.jar
├── META-INF/
│   └── MANIFEST.MF              Optional standard manifest
├── aml.properties               Required descriptor at archive root
└── example/
    └── Hello.class               entrypoint=example.Hello
```

A JAR is already an archive. A wrapper ZIP can contain `mods/hello.jar` and a readme. The manager extracts the selected mod to a temporary file and uses the validated ID for a new filename. It ignores other ZIP contents. Do not wrap the descriptor in a project folder inside the JAR. Include compiled inner classes when present.

## What contributors work on

```text
AirshipsModLoader/
├── build.py                     Offline build and checksums
├── src/aml/
│   ├── api/
│   │   ├── AirshipsMod.java     Public entrypoint interface
│   │   └── ModContext.java      Public services
│   ├── Loader.java              Agent, class visibility and hook dispatch
│   ├── Mod.java                 Metadata validation
│   ├── Plan.java                Shared dependency resolution and preview
│   └── LoadOrder.java           Ordering preferences and persistence
├── installer/
│   ├── Manager.java             Swing interface
│   ├── ModImport.java           Local JAR and ZIP validation
│   ├── AML.cmd                  Downloaded package entry
│   ├── GameManager.cmd          Installed command template
│   ├── AML.ps1                  Shared CLI and installation logic
│   └── steam.ps1                Game locator
├── examples/                    Hello.java and aml.properties
├── tests/                       JVM, installer and manager fixtures
├── docs/                        Guides, screenshots and design records
├── .github/workflows/test.yml   Windows checks
└── out/                         Generated locally, ignored by Git
```

## What the build produces

| Artifact under `out/` | Consumer |
| --- | --- |
| `AML-0.1.3-windows.zip` | Players. Extract fully and run AML.cmd. Includes manager, loader, installer scripts, documentation, examples and license. |
| `aml-api.jar` | Developers. Compile-time dependency distributed separately. |
| `aml-loader.jar` | Startup agent with API and loader implementation. |
| `aml-manager.jar` | Optional manager with the metadata and ordering code needed for offline preview. |
| `hello.jar` | Independently compiled example mod. Install it separately to test the API. |
| `*.sha256` | SHA-256 digest of the corresponding artifact. |

Inside the Windows package, `GameManager.txt` is the installed command template. The installer copies it to the game directory as `AML.cmd`. A downstream mod bundle may add `bundle.json`, a mod JAR, its digest and additional player instructions. The standalone loader has no dependency on that mod.
