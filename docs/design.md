# Design record, 0.1

Windows Steam 342560 build 25532066 uses Packr, jre 8u202, asplit-A.zip and
asplit-B.zip with manifest dependencies under lib. Steam starts Airships.exe.
A copied executable ran a probe with vmArgs -javaagent. In the previous
standalone editor mod test Steam tracked that executable and the editor
worked with Capybara enabled. That was a different agent.

Packr builds its URL loader after premain. Append both archives early using
Instrumentation to make game and helper classes visible in one system loader.
One premain keeps startup work bounded to discovery and targeted load hooks.
ASM would simplify instruction edits and Byte Buddy adds higher-level advice
at greater footprint. Either can be shaded by mods. Neither is needed for
dispatch. Whole class overrides are order-dependent and cannot compose.

The 2014 https://zarkonnen.com/airships/mod_example_imperial_cannon describes
loose mods/ classes ahead of Airships.jar. Today's classPath lacks that entry.
The setup, future-of-modding and Nexus pages were unavailable during review.
The supplied Nexus 39 manual ZIP (0.1.1) README and payload config show
BallisticsCode first and com.ballisticsoverhaul.D196CrashBootstrap as main.
Do not merge these configurations. No third-party code was run.

## Manager decision

|Option|Experience and recovery|Cost and portability|
|---|---|---|
|Properties and CLI|Manual but works before startup|Smallest, portable config, Windows installer|
|Separate Swing utility|Works after a crash, extra download|Small JAR, Java 8, extra distribution|
|Swing installer plus manager|One download, recovery without game|Same runtime, moderate UI tests, no game UI dependency|
|In-game screen|Convenient until startup fails|Version-sensitive patches and rendering work, highest maintenance|

Use a separate optional Swing JAR bundled with the installer. Keep all
operations available without graphics. No new runtime or network service.
Linux, macOS and Deck need launcher, permissions and path testing before
support. A JVM accepting -javaagent is required on each.
