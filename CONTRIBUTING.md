# Contributing to AML

## Build and test locally

Use Windows PowerShell, Python 3.13 and a JDK 21 installation. Set `JAVA_HOME` to the JDK folder. Run from the repository root.

```powershell
python build.py
python tests/check.py
python examples/run.py
.\tests\installer.ps1
.\tests\launch.ps1
```

The build uses standard JDK and Python tools without downloading dependencies. It compiles Java 8 bytecode and writes [release artifacts](docs/files.md) under `out/`. The example compiles against the API artifact alone. A game installation is unnecessary for these tests.

- `tests/check.py` runs the agent against synthetic classes. It checks dependency resolution, metadata errors, hooks, ordering, startup failures, safe mode and the launch report.
- `tests/installer.ps1` uses temporary game files. It checks package import, upgrades, ownership, preservation of launcher settings, recovery and uninstall. It also runs the Swing panel tests offscreen.
- The [test record](docs/testing.md) distinguishes automated checks from gameplay testing. Use a disposable installation for native launcher tests.

## Design and compatibility

Read the [design record](docs/design.md) before changing launcher integration. Keep Swing outside the core and game-specific patches in separate mods. Only `aml.api` is a public mod contract. See the [developer guide](docs/developers.md) before changing it.

While AML is at 0.x, a minor release may break the API. Patch updates preserve the public API and install layout. Changes to metadata, load order or failure handling need a fixture and updates to the player and developer guides. Do not contribute proprietary assets or game source.

## Release checklist

1. Align the version in the build, manifest, loader, installer, tests and guides. Update the changelog.
2. Run the tests above. Compare SHA-256 values across two builds with the same toolchain. Verify the standalone ZIP contains the documented tools and embedded images.
3. Check that the README's example commands still compile and that the manager screenshots match the current interface. The screenshots are offscreen renders. The longer list uses synthetic data.
4. Test supported game versions separately. Record untested combinations and known issues. Share checksums through a trusted channel when distributing artifacts.

CI runs checks only. The MIT license covers AML sources. The game and JDK are external prerequisites.
