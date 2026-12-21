# Local candidate verification

On Windows with JDK 21 and bundled 8u202, repeated builds produced identical
JAR and installer ZIP hashes. The local synthetic suite passed invalid metadata,
duplicates, dependency order, missing and cyclic requirements, conflicts, API
and game mismatch, failed initialization, global and individual switches,
safe mode and a byte substitution fixture. The Windows fixture passed repeat
installation, newer compatible version reuse, incompatible version refusal,
repair after file replacement, detach, reinstall and uninstall. Version
transitions used simulated installation records.

A downstream integration suite copied Airships.exe, jre, lib and both archives.
A probe main loaded a real editor class and checked a transformation marker.
It passed with a UI mod and the greeting example, with the UI mod disabled,
in safe mode, detached, with no mods and after uninstall. The probe did not
render gameplay. Live migration verified launcher arguments, backup and JAR
digests only. Swing panel renders and controls were checked offscreen with single and multiple rows. No live Steam run with AML, interactive desktop UI test, official
mod regression, achievements, overlay, playtime, real Steam verification,
non-Windows tests or hosted CI run yet.

Open issues: initialization cannot undo arbitrary code or remove appended
JARs. Transformers register after all initializers. An eager initializer can
load targets too early. Game version is a single-class heuristic. Installer
changes are atomic per file, not transactional across files. Inspect the
log for runtime compatibility. The manager previews metadata and reports prior overlaps. It cannot prove bytecode compatibility.
