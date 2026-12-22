# AML player reference

Open **AML.cmd** beside Airships.exe. In Steam, select Airships and choose **Manage → Browse local files** to find it. Choose **Launch game** to start through Steam. AML checks for an existing game or pending launch. **Loaded last launch** counts successful initializations in the last AML report. A dash means no report is available. The manager can be closed.

## Install and update

Close Airships, extract the full Windows package and open its AML.cmd. Choose **Install**, **Update** or **Repair / Enable**. The installer searches Steam libraries for app 342560. It backs up Airships.json before changing its launch arguments. It leaves Airships.exe, the game archives, saves and Workshop files alone.

If discovery fails, open PowerShell in the extracted folder and pass the folder that contains Airships.exe.

```powershell
.\AML.cmd -Game "D:\SteamLibrary\steamapps\common\Airships Conquer the Skies"
```

Use the downloaded package to update or repair AML. The installed AML.cmd already knows its game directory. A compatible newer loader is retained. If the installer detects an incompatible version, check the release requirements before uninstalling anything. An upgrade from a recognized 0.1.0 launch entry copies mods and settings from LocalAppData and retains the old copy for recovery.

Only install **trusted Java mods**. They have your Windows permissions. Do not share write access to the game directory with people you wouldn't trust to run code.

## Manage Java mods

Choose **Install Mod…** and select a JAR or ZIP. Check the name and version before confirming. For a ZIP with several mods, select one at a time. AML imports only the selected JAR. The importer allows up to 64 MiB per JAR, 128 MiB total, 64 JAR candidates and 10,000 ZIP entries. A normal Workshop mod, an installer or a resource-only ZIP won't work here.

Check a row or press Space to toggle it. Drag numbered rows to set load order. **Refresh** scans local files. Hover for details. Changes apply when you next start the game.

**Last launch** shows initialization results from the last recorded AML start. **Logs** opens the diagnostic files. Two mods targeting the same class may work together, but a later transformation can fail if it expects the original bytes. If you're investigating a problem, test each mod alone before trying them together.

**Enable all** and **Disable all** sit to the right of **Automatic Order**. They change every checkbox, including mods that were previously disabled. They preserve configuration and load order. Enable all cannot bypass compatibility checks, global settings or missing dependencies. If you have a mix of enabled and disabled mods, note your selections before using either action.

## Automatic Order

AML uses automatic order until you move a row. To switch back, choose **Automatic Order**. **Cancel** or closing the prompt keeps your saved order. **Use Automatic Order** permanently deletes `load-order.txt` and recalculates the list. Your checkboxes stay unchanged. The button is disabled when there is no custom order to discard.

AML reads each enabled mod's `aml.properties` inside its JAR. At each step it uses these rules.

1. **Required dependencies** (`requires`) must load first. A missing or failed requirement blocks the dependent mod.
2. **Optional dependencies** (`optional`) get a chance to load first when available. A missing optional mod is fine.
3. **Ties** go to the first internal `id` in alphabetical order, regardless of display name or filename. A custom order breaks ties before IDs do.

For example, suppose `atlas` requires `library`, `badges` optionally uses `library`, and `colors` and `library` have no dependencies. AML loads **colors → library → atlas → badges**. First, `colors` wins the tie with `library`. Once `library` loads, `atlas` wins the tie with `badges`.

Disable `library` and the order becomes **badges → colors**. AML skips `atlas` because its requirement is missing. Check **Last launch** for actual results after starting the game.

## Recovery

- **Game crashes after adding a mod.** Close the game, uncheck the suspect mod and retry. For a clean test, **Disable AML** detaches the loader while preserving your checkboxes. Choose **Enable AML** to reconnect it. To test individual mods with the loader attached, use **Disable all**, then check one mod and its requirements at a time.
- **Advanced troubleshooting.** Safe mode is available through the command line only. It keeps AML attached and skips all Java mods without changing checkboxes. If the manager says **Mods paused by CLI**, run the Normal command below and refresh. Check AML/logs/aml-0.log for details.
- **Missing or corrupt loader.** Use **Disable AML** or the Disable command below. Safe mode needs a working loader. Reinstall from a verified package to repair.
- **Manager won't open.** Use the extracted package's AML.cmd or its command line. If you see a checksum error, get a clean package. Don't edit checksum files to suppress the error.
- **Damaged Airships.json.** Compare the current file with AML/backups before restoring any settings. A backup may predate a game update or another mod. Steam file verification can restore game files and remove the launch entry. Back up other intentional game-file changes first.
- **Other Java loaders.** A custom main class or class path can change how game classes load. The installer refuses unsupported layouts. Follow the other loader's removal instructions before switching.

## Commands for recovery and maintenance

Run commands in PowerShell from the folder containing AML.cmd. Use the extracted package for first installation, updates and repair. Keep the game closed.

| Command | Effect |
| --- | --- |
| `.\AML.cmd` | Open the graphical manager |
| `.\AML.cmd -Action Install` | Install or reconnect AML. |
| `.\AML.cmd -Action List` | List installed filenames, including disabled JARs |
| `.\AML.cmd -Action Off -Mod hello.jar` | Disable hello.jar |
| `.\AML.cmd -Action On -Mod hello.jar` | Enable hello.jar.off using its original filename |
| `.\AML.cmd -Action Remove -Mod hello.jar` | Delete the mod JAR immediately. Keep its configuration. |
| `.\AML.cmd -Action Safe` / `.\AML.cmd -Action Normal` | Enter or exit safe mode |
| `.\AML.cmd -Action Logs` / `.\AML.cmd -Action Config` | Open the logs or mod configuration folder |
| `.\AML.cmd -Action Disable` | Remove AML's launch argument while keeping its files |
| `.\AML.cmd -Action Uninstall` | Detach AML and remove its managed programs. Retain mods, preferences, backups and logs. |

## Settings

Edit `AML/aml.properties` with the game closed. Save a copy first. A typical configuration is shown below.

```properties
enabled=true
strict=true
level=INFO
# mod.hello=false
```

- `enabled=false` bypasses initialization while leaving the agent attached.
- `strict=true` skips mods whose specified game versions don't match. Disabling strict checks can run incompatible code. It won't fix API mismatches.
- `level=FINE` logs hook registrations and the defining loader and code source when targets load. Restart and open the affected feature. Check `logs/aml-0.log` for `transformed`, `declined`, `failed on` or `missed`. A decline can be intentional. [Read the diagnostic guide](developers.md#read-the-log) and restore `INFO` afterwards.
- `mod.hello=false` suppresses the ID `hello` even when its JAR is checked. Remove that line or set it to true to allow the mod.

## Manual installation for experienced users

The supported Windows Packr build uses `asplit-A.zip` and `asplit-B.zip`. Back up Airships.json. Create AML and AML/mods under the game directory. Place aml-loader.jar in AML. Append one JSON string like the following to the existing `vmArgs` array, preserving the other entries and replacing the path with your own.

```json
"-javaagent:D:\\SteamLibrary\\steamapps\\common\\Airships Conquer the Skies\\AML\\aml-loader.jar"
```

This installs only the agent. Place trusted mod JARs in AML/mods. To remove an unmanaged installation, delete that exact argument before removing the loader JAR. Don't replace the entire configuration with an old backup.
