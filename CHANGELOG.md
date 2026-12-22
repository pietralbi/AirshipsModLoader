# 0.1.7

- Preserve the last accepted class bytes when a hook declines, throws or returns malformed output. AML checks class identity and structure without loading targets. The JVM still verifies bytecode.
- Warn when a registered target has already loaded. Set `level=FINE` to see the defining loader and code source as targets load.
- Document shared library mods using `requires` and test dependency ordering, class visibility and collisions. Public API 0.1 and Java 8 support are unchanged.
- Verified all three ModuleGrid 0.2.1 transformations in the Airships 1.2.15.3 editor through Steam/Packr and repeated the test with final AML 0.1.7 and Module Grid 0.2.2. See the [test record](docs/testing.md).

# 0.1.6

Launch game opens Airships through Steam and guards against duplicate launches.

# 0.1.5

Fixed incorrect detached status for Windows paths with different capitalization. The manager now separates installed mods from successful loads on the last recorded AML launch.

# 0.1.4

Dedicated setup for installation, updates and repair. The installed shortcut opens the manager. Standalone mod installers can use the installed manager to import a single verified mod ID.

# 0.1.3

Added Enable all and Disable all beside Automatic Order. Renamed Reset Order to Automatic Order and added confirmation before discarding a custom order. Safe mode remains available through the command line. Disable AML preserves the current mod selections.

Single load-order column, dependency-aware row moves, Last launch diagnostics and grouped movement icons. The player guide now includes three manager views. Developer documentation covers the API, packaging and file layout.

# 0.1.2

Checkboxes, keyboard toggles and dependency-aware priority with drag and drop.

# 0.1.1

Game-local AML folder, manager entry beside Airships.exe, migration from 0.1.0, compact Swing controls and tooltips.

# 0.1.0 (local candidate)

Initial Java 8 loader, API, example, Windows CLI and external Swing manager.
