param([string]$Game,[string]$InstallParent=$env:LOCALAPPDATA,[switch]$Check)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\steam.ps1"
. "$PSScriptRoot\Wizard.ps1"
$product='Airships Mod Loader'
$release='0.1.7'
function Get-SetupPlan {
    $root="$gamePath\AML"
    $state="$root\installation.txt"
    $title='Install Airships Mod Loader'
    $button='Install'
    $note='Adds AML to the Steam launcher for this game and installs the mod manager.'
    if ([IO.File]::Exists($state)) {
        $lines=[IO.File]::ReadAllLines($state)
        $version=[version]$lines[1]
        if ($lines[0] -ne "$gamePath\Airships.json" -or $version.Major -ne 0 -or $version.Minor -ne 1) {
            throw 'This AML installation belongs to another game or is incompatible. Check the game folder below.'
        }
        $title="AML $version is already installed"
        if ($version -gt [version]$release) {
            return @{Title=$title;Detail='A newer version is installed. Keep it and use AML.cmd beside Airships.exe to manage mods.';Blocked=$true;Button='Check again'}
        }
        $button=if ($version -eq [version]$release) { 'Repair / Enable' } else { "Update to $release" }
        $note='Setup restores the loader and manager and enables AML. Your mods, settings and load order are retained.'
    }
    return @{Title=$title;Button=$button;Detail="$note`r`n`r`nClose Airships before continuing. Install Module Grid and other mods separately.";Finish='AML is configured. Run AML.cmd beside Airships.exe to manage mods. To install Module Grid, run its separate setup. Launch Airships from Steam.'}
}
function Invoke-Installation {
    if ((Get-SetupPlan).Blocked) { throw 'A newer AML is installed.' }
    & "$PSScriptRoot\AML.ps1" -Action Install -Game $gamePath -InstallParent $InstallParent
}
try { $gamePath=Find-AirshipsGame -Game $Game }
catch {
    if ($Check) { throw }
    Add-Type -AssemblyName System.Windows.Forms
    [void][Windows.Forms.MessageBox]::Show($_.Exception.Message,"$product Setup",'OK','Warning')
    return
}
if ($Check) { Get-SetupPlan; return }
Show-Setup
