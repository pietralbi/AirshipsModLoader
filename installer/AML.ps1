param(
 [ValidateSet('Manage','Install','Disable','Uninstall','Safe','Normal','List','Off','On','Remove','Logs','Config')]
 [string]$Action='Manage',
 [string]$Game,
 [string]$InstallParent=$env:LOCALAPPDATA,
 [string]$Mod
)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\steam.ps1"
$found=Find-AirshipsGame -Game $Game
$previous=Join-Path $InstallParent 'AirshipsModLoader'
$root=Join-Path $found AML
$entryFile=Join-Path $found AML.cmd
$localKit=$PSScriptRoot -eq $root
$mods=Join-Path $root mods
$jar=Join-Path $root 'aml-loader.jar'
$utf8=[Text.UTF8Encoding]::new($false,$true)
function Get-Digest($File) {
    $stream=[IO.File]::OpenRead($File)
    $hash=[Security.Cryptography.SHA256]::Create()
    try { [BitConverter]::ToString($hash.ComputeHash($stream)).Replace('-','') }
    finally { $stream.Dispose(); $hash.Dispose() }
}
function Publish-File($Temp,$Target) {
    if ([IO.File]::Exists($Target)) {
        $old="$Temp.old"
        [IO.File]::Replace($Temp,$Target,$old)
        [IO.File]::Delete($old)
    } else { [IO.File]::Move($Temp,$Target) }
}
function Write-Atomic($Target,$Value) {
    $tmp="$Target.$([guid]::NewGuid()).tmp"
    try {
        [IO.File]::WriteAllText($tmp,$Value,$utf8)
        Publish-File $tmp $Target
    } finally { [IO.File]::Delete($tmp) }
}
function Install-Verified($Name,$Target) {
    if ($Name -notmatch '^[a-z0-9_-]+\.jar$') { throw 'Invalid package name' }
    $tmp="$Target.$([guid]::NewGuid()).tmp"
    try {
        [IO.File]::Copy("$PSScriptRoot\$Name",$tmp)
        $expected=[IO.File]::ReadAllText("$PSScriptRoot\$Name.sha256").Trim()
        if ((Get-Digest $tmp) -ne $expected) { throw "Checksum mismatch for $Name" }
        Publish-File $tmp $Target
    } finally { [IO.File]::Delete($tmp) }
}
function Copy-Settings($Source,$Target) {
    $item=Get-Item -LiteralPath $Source -Force
    if ($item.LinkType) { throw "Cannot migrate linked path $Source" }
    if ($item.PSIsContainer) {
        [IO.Directory]::CreateDirectory($Target) | Out-Null
        foreach ($child in Get-ChildItem -LiteralPath $Source -Force) {
            Copy-Settings $child.FullName (Join-Path $Target $child.Name)
        }
    } elseif (![IO.File]::Exists($Target)) {
        [IO.File]::Copy($Source,$Target)
    } elseif ((Get-Digest $Target) -ne (Get-Digest $Source)) {
        throw "Migration conflict at $Target. Both copies retained."
    }
}
function Copy-Tool($Source,$Target) {
    $tmp="$Target.$([guid]::NewGuid()).tmp"
    try {
        [IO.File]::Copy($Source,$tmp)
        Publish-File $tmp $Target
    } finally { [IO.File]::Delete($tmp) }
}
$tools='AML.ps1','steam.ps1','aml-manager.jar.sha256','aml-loader.jar.sha256','README.md','LICENSE'
if ($Action -in 'Safe','Normal') {
    $flag=Join-Path $root safe-mode
    if ($Action -eq 'Safe') { Write-Atomic $flag 'No mods' } else { [IO.File]::Delete($flag) }
    Write-Host "Mode: $Action"
    return
}
if ($Action -in 'On','Off','Remove') {
    if ($Mod -notmatch '^[a-z0-9_.-]+\.jar$') { throw 'Select a mod filename' }
    $file=Join-Path $mods $Mod
    if ($Action -eq 'On') { [IO.File]::Move("$file.off",$file) }
    elseif ($Action -eq 'Off') { [IO.File]::Move($file,"$file.off") }
    elseif ([IO.File]::Exists($file)) { [IO.File]::Delete($file) }
    else { [IO.File]::Delete("$file.off") }
    Write-Host "$Mod $Action"
    return
}
if ($Action -in 'Logs','Config') {
    $dir=Join-Path $root $Action.ToLowerInvariant()
    [IO.Directory]::CreateDirectory($dir) | Out-Null
    Invoke-Item -LiteralPath $dir
    return
}
if ($Action -eq 'List') {
    Get-ChildItem -LiteralPath $mods -File | Select-Object -ExpandProperty Name
    return
}
if ($Action -eq 'Manage') {
    $manager="$PSScriptRoot\aml-manager.jar"
    if ((Get-Digest $manager) -ne [IO.File]::ReadAllText("$manager.sha256").Trim()) { throw 'Manager checksum mismatch' }
    if ($localKit) {
        # A running JVM locks its JAR on Windows. Use a disposable copy so
        # the manager can uninstall its own files.
        $shadow=Join-Path ([IO.Path]::GetTempPath()) "aml-$([guid]::NewGuid()).jar"
        [IO.File]::Copy($manager,$shadow)
        $manager=$shadow
    }
    Start-Process -FilePath "$found\jre\bin\javaw.exe" -WorkingDirectory $PSScriptRoot -ArgumentList "-jar ""$manager"" ""$found"" ""$InstallParent"""
    return
}
$path=Join-Path $found Airships.json
$option="-javaagent:$jar"
$owner=Join-Path $root 'installation.txt'
$state=if ([IO.File]::Exists($owner)) { [IO.File]::ReadAllLines($owner) }
if ($state -and $state[0] -ne $path) { throw 'AML already belongs to another installation.' }
$spec=$null; $on=$Action -eq 'Install'
$original=[IO.File]::ReadAllText($path,$utf8)
$config=ConvertFrom-Json -InputObject $original
$pattern='"vmArgs"\s*:\s*(?<array>\[(?:[^"\[\]]|"(?:\\.|[^"\\])*")*\])'
$hits=[regex]::Matches($original,$pattern)
if ($hits.Count -ne 1 -or $config.vmArgs -isnot [array]) { throw 'Expected one vmArgs array.' }
$array=$hits[0].Groups['array']
$keep=@(foreach ($item in $config.vmArgs) {
    if ($item -isnot [string]) { throw 'Invalid JVM argument.' }
    if ($item -ne $option) { $item }
})
$count=$config.vmArgs.Count-$keep.Count
$change=($on -and $count -ne 1) -or (!$on -and $count -gt 0)
if ($on) {
    if ($config.mainClass -cne 'com.zarkonnen.airships.Main' -or
        ($config.classPath -join ';') -cne 'asplit-A.zip;asplit-B.zip' -or
        $config.jrePath -ne 'jre' -or $jar.Contains('=')) { throw 'Unsupported launcher or code override. Restore stock classPath and mainClass.' }
    foreach ($part in 'Airships.exe','jre\bin\java.exe','asplit-A.zip','asplit-B.zip','lib\CatEngine.jar') {
        if (![IO.File]::Exists("$found\$part")) { throw "Missing $part" }
    }
    $oldOption="-javaagent:$previous\aml-loader.jar"
    $migrate=$keep -contains $oldOption
    if ($migrate) {
        $prior=[IO.File]::ReadAllLines("$previous\installation.txt")
        if ($prior[0] -ne $path -or [version]$prior[1] -gt [version]'0.1.3') { throw 'Check previous AML ownership and version.' }
        $keep=@($keep -ne $oldOption)
        $change=$true
    }
    if (!$state) {
        foreach ($file in $tools + @('aml-manager.jar')) {
            if ([IO.File]::Exists("$root\$file")) { throw "Unmanaged file in AML folder: $file" }
        }
    }
    if (!$state -and ([IO.File]::Exists($entryFile) -or [IO.File]::Exists("$root\AML.ps1"))) { throw 'Unmanaged AML files in the game folder. Refusing to overwrite.' }
    if ($keep -like '-javaagent:*') { Write-Warning 'Additional agent detected. Check compatibility.' }
    if ($keep -like '-javaagent:*\aml-loader.jar*') { throw 'Another AML installation is active.' }
    if (!$state -and [IO.File]::Exists($jar)) { throw 'Unowned loader found.' }
    $bundle="$PSScriptRoot\bundle.json"
    if ([IO.File]::Exists($bundle)) {
        $spec=ConvertFrom-Json -InputObject ([IO.File]::ReadAllText($bundle))
        if ($spec.id -cnotmatch '^[a-z][a-z0-9_-]{0,62}$') { throw 'Invalid bundle ID' }
        if ($spec.legacy -and $spec.legacy -match '^[a-zA-Z0-9 _-]+$') {
            $legacy=Join-Path $InstallParent $spec.legacy
            if ($spec.oldJar -notmatch '^[a-z0-9_-]+\.jar$') { throw 'Invalid legacy file' }
            $old="-javaagent:$legacy\$($spec.oldJar)=packr"
            if ($keep -contains $old) {
                $keep=@($keep -ne $old)
                $prefs=$spec.preferences
                if ($prefs -match '^[a-z0-9_-]+\.properties$' -and [IO.File]::Exists("$legacy\$prefs")) {
                    $dest=[IO.Directory]::CreateDirectory("$root\config\$($spec.id)")
                    if (![IO.File]::Exists("$($dest.FullName)\$prefs")) { [IO.File]::Copy("$legacy\$prefs","$($dest.FullName)\$prefs") }
                }
                $change=$true
            }
        }
    }
    $keep+=$option
}
if ($change) {
    $json=ConvertTo-Json -InputObject $keep -Compress
    $next=$original.Remove($array.Index,$array.Length).Insert($array.Index,$json)
    $check=ConvertFrom-Json -InputObject $next
    if (($check.vmArgs -join [char]0) -cne ($keep -join [char]0)) { throw 'Validation failed' }
}
if ($on) {
    [IO.Directory]::CreateDirectory($mods) | Out-Null
    if ($migrate -and !$state) {
        foreach ($leaf in 'mods','config','aml.properties','safe-mode','load-order.txt') {
            if (Test-Path -LiteralPath "$previous\$leaf") { Copy-Settings "$previous\$leaf" "$root\$leaf" }
        }
    }
    $version=[version]'0.1.3'
    $installed=if ($state) { [version]$state[1] }
    if ($installed -and ($installed.Major -ne 0 -or $installed.Minor -ne 1)) { throw 'Incompatible AML. Review and uninstall explicitly before replacing.' }
    if ($spec) {
        $name=$spec.id+'.jar'
        $target=Join-Path $mods $name
        if ([IO.File]::Exists("$target.off")) { $target+='.off' }
        if ((Get-Digest "$PSScriptRoot\$name") -ne [IO.File]::ReadAllText("$PSScriptRoot\$name.sha256").Trim()) {
            throw 'Mod checksum mismatch'
        }
        if ([IO.File]::Exists($target)) {
            Add-Type -AssemblyName System.IO.Compression.FileSystem
            $archive=[IO.Compression.ZipFile]::OpenRead($target)
            try {
                $entry=$archive.GetEntry('aml.properties')
                if (!$entry -or $entry.Length -gt 16384) { throw 'Unknown JAR at mod destination' }
                $reader=[IO.StreamReader]::new($entry.Open())
                try { $descriptor=$reader.ReadToEnd() } finally { $reader.Dispose() }
                if ($descriptor -cnotmatch ('(?m)^id='+$spec.id+'\r?$')) { throw 'A different mod owns that filename' }
            } finally { $archive.Dispose() }
        }
    }
    if ($installed -gt $version -and ![IO.File]::Exists($jar)) { throw 'Repair with the newer AML package' }
    if (!$installed -or $installed -le $version) {
        if (!$localKit) {
            Install-Verified 'aml-manager.jar' "$root\aml-manager.jar"
            Install-Verified 'aml-loader.jar' $jar
        } elseif ((Get-Digest $jar) -ne [IO.File]::ReadAllText("$root\aml-loader.jar.sha256").Trim()) {
            throw 'Repair using the downloaded AML package.'
        }
        Write-Atomic $owner ($path+[Environment]::NewLine+$version+[Environment]::NewLine+(Get-Digest $jar))
        if (!$localKit) {
            foreach ($tool in $tools) {
                # Keep the installed quick reference usable without the extracted ZIP.
                $source=if ($tool -eq 'README.md') { 'docs\players.md' } else { $tool }
                Copy-Tool "$PSScriptRoot\$source" "$root\$tool"
            }
            Copy-Tool "$PSScriptRoot\GameManager.txt" $entryFile
        }
    } elseif ((Get-Digest $jar) -ne $state[2]) { throw 'Repair newer AML with its matching package.' }
    else { Write-Host "Reusing AML $installed" }
    if (![IO.File]::Exists("$root\aml.properties")) {
        Write-Atomic "$root\aml.properties" ("enabled=true","strict=true","level=INFO" -join [Environment]::NewLine)
    }
    if ($spec) {
        Install-Verified $name $target
        Write-Host "Installed $name"
    }
}
if ($change) {
    if ([IO.File]::ReadAllText($path,$utf8) -cne $original) { throw 'Launcher changed. Retry.' }
    $dir=[IO.Directory]::CreateDirectory("$root\backups")
    [IO.File]::Copy($path,"$($dir.FullName)\$([guid]::NewGuid()).json")
    Write-Atomic $path $next
}
if ($Action -eq 'Uninstall' -and $state) {
    if ([IO.File]::Exists($jar) -and (Get-Digest $jar) -ne $state[2]) { throw 'Unrecognized loader left in place. Injection disabled.' }
    [IO.File]::Delete($jar)
    if ([IO.File]::Exists($entryFile) -and [IO.File]::ReadAllText($entryFile).Contains('rem AML installed manager')) {
        [IO.File]::Delete($entryFile)
    }
    foreach ($tool in $tools + @('aml-manager.jar')) { [IO.File]::Delete("$root\$tool") }
    [IO.File]::Delete($owner)
}
Write-Host "$Action complete. Mods and preferences retained."
