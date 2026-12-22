# AML 0.1.7 verification

## Live Steam and Packr smoke test

On 22 December 2026 both packaged upgrades passed on Windows with Airships 1.2.15.3 (Steam build 25532066, Packr, Java 8u202). AML Setup upgraded 0.1.6 to 0.1.7. The first release run passed with Module Grid 0.2.1. Module Grid Setup then upgraded 0.2.1 to 0.2.2 without changing Airships.json. The installed loader, manager and mod matched their release checksums.

The final Steam launch logged `AML 0.1.7 startup` and `Loaded modulegrid 0.2.2`. Opening **Design & Fight → Airship Editor** produced one successful transformation per target. AML logged no missed hooks, declines, warnings or errors.

| Target | Defining loader | Code source | Outcome |
| --- | --- | --- | --- |
| `EditMode$1` | `sun.misc.Launcher$AppClassLoader@18b4aac2` | `asplit-A.zip` | Transformed |
| `EditInfoPanel` | `sun.misc.Launcher$AppClassLoader@18b4aac2` | `asplit-A.zip` | Transformed |
| `EditPalettePanel` | `sun.misc.Launcher$AppClassLoader@18b4aac2` | `asplit-A.zip` | Transformed |

The loader identity suffix is specific to this JVM. The editor displayed four columns of modules with prices. Page Up widened the sidebar, Page Down restored it and Enter opened Search. Typing `z` narrowed the grid to one result. Steam confirmed exit. The original preferences and INFO logging were restored.

**Coverage limit.** Automated clicks missed the column buttons, so changing column count with the mouse remains unverified in the live editor. Automated layout and preference tests cover column calculations and persistence separately. Both Workshop installers passed local checksum and extraction checks. Publishing and subscriber delivery were outside this test.

| Installed file | SHA-256 |
| --- | --- |
| `aml-loader.jar` | `37fdd214a87141551e6cdcdc5f8073f5f7b8ae00e9431aceff4fb66da73cf31a` |
| `aml-manager.jar` | `2817e39e7873ff5a20d20368f8d291f1801a1cd98e534a07ce592c55b80a74d8` |
| `modulegrid.jar` | `48eea00e6b2c3639477e0a53c107bcd9c9096357647ba551c619d2a3ebfca613` |

## Example checks

The [example runner](../examples/README.md) passed on Java 8u202 with AML 0.1.7 and full verification. The matching target printed `patched`, the changed target printed `changed` after a decline and the missing-library run printed `original`. These synthetic tests run separately from the live Steam test.

## Release checks on Windows

The 0.1.7 build used Python 3.13 and JDK 25 with `--release 8`. The synthetic suite runs with `-Xverify:all` on the build JDK and Java 8u202. It covers metadata, dependency order and failures, shared libraries, duplicate class precedence, strict and permissive fingerprints, early target loading, parent delegation, safe mode and ordered hook recovery after declines, exceptions and malformed output.

Run `tests/installer.ps1` for import, offscreen manager and installation checks, including simulated upgrades, downgrade protection, repair, detach and uninstall. Run `tests/launch.ps1` separately for the mocked Steam launch guard. The separate ModuleGrid smoke harness checks real editor classes, 4,500 sprite layouts, row packing and preference persistence across JVMs.

## Limits

This smoke test does not cover achievements, overlay, playtime, Steam file verification, other game builds or non-Windows systems.

Initialization cannot undo arbitrary code or remove appended JARs. Transformers register after all initializers. An eager initializer can load targets too early. Game version is a single-class heuristic. Installer changes are atomic per file, not transactional across files. The manager previews metadata and reports prior overlaps. It cannot prove bytecode compatibility.

## Repeating the checks

Set `AML_JAVA` to a Java 8 executable and run `python tests/check.py` with `JAVA_HOME` pointing to the build JDK. Unset `AML_JAVA` to test the build JDK. Fixtures use no game files.

For a separate live smoke test, verify the installed agent checksum matches the candidate, enable ModuleGrid on a supported build and set `level=FINE`. Launch normally from Steam. Open the ship editor, check palette resizing and labels, then exit normally. Confirm all three ModuleGrid targets have loader/source entries and transformed outcomes without missed hooks. Restore the prior logging level.
