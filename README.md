<img align="left" src="docs/images/icons/aml-64.png" width="64" height="64" alt="AML shield">

# Airships Mod Loader

Java 8 mod loader and manager for Airships: Conquer the Skies. Launch through Steam, order mods by dependency and diagnose class transformations without modifying game archives.

**AML 0.1.7** keeps the last accepted class bytes when a mod declines, throws or returns an obviously malformed class. It warns about targets loaded too early and can log where each target came from. [Read the live Steam results](docs/testing.md).

Use **Launch game** in the manager to start Airships through Steam. AML checks for an existing game or pending launch first. You can close the manager before playing.

**Already installed?** In Steam, open Airships → **Manage → Browse local files**. Double-click **`AML.cmd`** beside `Airships.exe` to manage mods.

[First installation](#first-installation) · [Manage mods](#manage-mods) · [Recovery](#game-recovery) · [Create a mod](#create-a-mod) · [API and packaging](docs/developers.md)

![AML configured with Module Grid checked, first in the load order and marked Ready](docs/images/manager.png)

*The manager with one example mod installed. Standalone AML starts with an empty list.*

## First installation

AML 0.1.7 is an experimental Windows build for Airships 1.2.15.3 on Steam. It uses the game's bundled Java 8. Players don't need a JDK or Python.

1. Close Airships and extract [AML-0.1.7-windows.zip](https://github.com/pietralbi/AirshipsModLoader/releases/latest).
2. Run **AML.cmd** from the extracted folder. Choose **Install**, **Update** or **Repair / Enable** as offered. Existing mods and settings are kept.
3. Choose **Finish** or **Open Mod Manager**. To add [Module Grid](https://github.com/pietralbi/airships-module-grid/releases/latest), run its separate setup after AML.
4. Launch through Steam. Open **AML.cmd** beside Airships.exe for management and **Tools → Last launch**.

![First-time AML setup](docs/images/installer.png)

**Can't find the ZIP?** A source checkout contains the code. [Build the Windows package](CONTRIBUTING.md) to create it under `out/`.

> **Only install Java mods you trust.** They can read and change files with your Windows account's permissions. Everyone using the same game folder shares its Java mods. Keep regular Workshop data mods in the game's own mod system.

## Manage mods

Close the game before making changes. The manager works even when a mod prevents the game from starting.

| I want to… | In the manager |
| --- | --- |
| Add a mod | Choose **Install Mod…**, select an AML JAR or ZIP, and confirm the mod name and version. If several mods are offered, pick one and repeat as needed. |
| Update a mod | Select the new package with **Install Mod…**. AML matches the mod ID, asks before replacing it and preserves disabled state. |
| Turn a mod on or off | Click its checkbox or select its row and press **Space**. Settings are retained. |
| Change every checkbox | **Enable all** checks every installed mod. **Disable all** unchecks them all. Both keep your settings and saved load order. Enabling all also selects mods you had previously turned off. |
| Change load order | Drag a numbered row or use the four arrow buttons to move it to the top, up one, down one or to the bottom. [**Automatic Order**](docs/players.md#automatic-order) asks before discarding your custom order. AML uses required dependencies, optional dependencies and finally mod IDs to decide what loads next. |
| Remove one mod | Select it, click **Remove mod** and confirm. Its settings and the loader stay in place. |
| Update AML | Extract the new release and choose **Update** in that package. Keep the existing `AML` folder. |

### Read the list

**Installed mods** counts files, including disabled mods. **Loaded last launch** counts successful initializations in the last AML report, even if you changed mods since then. A dash means no report is available. See **Tools → Last launch** for details.

**Load Order** shows the planned sequence for the next launch. Numbered mods load from top to bottom. Dependencies go first. If a move would break that order, the manager explains which mod needs to load first. A dash means the mod isn't scheduled to load.

![Example list with numbered mods, a shared target warning and blocked mods without numbers](docs/images/load-order.png)

*Illustrative list with simulated mods. The warnings demonstrate how to spot a problem.*

| Status | What to do |
| --- | --- |
| Ready | Metadata checks passed. Check **Last launch** after playing to confirm initialization. |
| Disabled | Check the box to enable the mod. If disabled in configuration, check `AML/aml.properties` too. |
| Missing or blocked | Install or enable the listed dependency. Check its own status if it's already installed. |
| Declared conflict | Disable one of the named mods. Changing order won't fix a declared conflict. |
| Last overlap | Two mods registered hooks for the same class. Hover for details. An overlap alone doesn't prove a problem. |
| Game mismatch or unsupported API | Use a compatible mod version. Check the game version and the mod's required AML API. |
| Duplicate ID or dependency cycle | Keep one copy of each mod. Report circular requirements to the authors. |

Hover over a row for its description and status details. **Last launch** records successful initialization order and failures. A mod can pass the preview and still fail at startup.

## Game recovery

1. Close Airships and open `AML.cmd` beside `Airships.exe`. Choose **Disable AML** to detach the loader without changing your mod selections. Retry from Steam.
2. If the game starts, quit it. Choose **Enable AML**, uncheck the suspected mod and try again. Check **Last launch** and **Logs** for errors.
3. To test mods one by one, choose **Disable all**, then check just the mod you want to test and its dependencies. AML stays active. **Enable all** checks every mod, so make a note of your previous selections first.

For troubleshooting with AML attached and your checkboxes unchanged, safe mode remains available from the command line only. Run `.\AML.cmd -Action Safe` from the game folder, then `.\AML.cmd -Action Normal` to resume normal loading.

To remove the loader, use **Uninstall AML** before deleting files or moving the game. Mods, settings, backups and logs are retained. If Steam verification removes AML's launch entry, rerun **Repair / Enable** from the extracted package.

[Player reference](docs/players.md) covers custom Steam libraries, command-line controls, settings, backups and manual recovery.

---

## Create a mod

**Loader release 0.1.7 · Public API 0.1 · Java 8 bytecode**

Run the [Java 8 examples](examples/README.md) to trace an observer and a guarded patch, then see what happens when the target changes or a required library is missing. No game files are needed.

Start with [Hello.java](examples/Hello.java) and its [descriptor](examples/aml.properties). This example writes a greeting to the AML log without changing gameplay.

```java
package example;

import aml.api.*;

public final class Hello implements AirshipsMod {
    public void initialize(ModContext context) {
        context.logger().info("Hello from AML on " + context.gameVersion());
    }
}
```

An AML mod is a JAR with a root descriptor and compiled classes in their Java package paths.

```text
hello.jar
├── aml.properties
└── example/
    └── Hello.class
```

Compile against `aml-api.jar`. AML supplies the API at runtime, discovers your entrypoint and handles injection. Your mod owns its compatibility checks, settings and transformations.

| Guide | Contents |
| --- | --- |
| [Developer guide](docs/developers.md) | Build and test the example, descriptor schema, API contracts, transformation hooks, dependencies and distribution |
| [Files and directories](docs/files.md) | Game installation, per-mod configuration, repository map and build artifacts |
| [Contributing](CONTRIBUTING.md) | Offline builds, tests, release checks and compatibility policy |
| [Design decisions](docs/design.md) · [Test record](docs/testing.md) | Launcher investigation, compatibility limits and what has been verified |

[Changelog](CHANGELOG.md) · [MIT license](LICENSE)

The [manager icon](docs/images/icons/AML.ico) adapts the Airships crest with AML lettering and colors. Original game artwork belongs to its respective owners and is excluded from the MIT software license. This is an unofficial community project.
