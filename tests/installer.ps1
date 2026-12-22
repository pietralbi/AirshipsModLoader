$ErrorActionPreference='Stop'
$root=New-Item -ItemType Directory -Path "$env:TEMP\aml-$([guid]::NewGuid())"
try {
    $out=(Resolve-Path "$PSScriptRoot\..\out").Path
    & "$env:JAVA_HOME\bin\javac.exe" --release 8 -Xlint:-options -cp "$out\aml-manager.jar" -d $root.FullName "$PSScriptRoot\ImportTest.java" "$PSScriptRoot\ManagerTest.java"
    if ($LASTEXITCODE) { throw 'Importer test compile failed' }
    & "$env:JAVA_HOME\bin\java.exe" -cp "$out\aml-manager.jar;$root" ImportTest $out "$root\imports"
    if ($LASTEXITCODE) { throw 'Importer tests failed' }
    Expand-Archive -LiteralPath "$PSScriptRoot\..\out\AML-0.1.7-windows.zip" -DestinationPath "$root\kit"
    $game=New-Item -ItemType Directory "$root\game"
    foreach ($f in 'Airships.exe','jre\bin\java.exe','asplit-A.zip','asplit-B.zip','lib\CatEngine.jar') {
        New-Item -ItemType File -Force "$game\$f" | Out-Null
    }
    $path="$game\Airships.json"
    $config='{"jrePath":"jre","mainClass":"com.zarkonnen.airships.Main","classPath":["asplit-A.zip","asplit-B.zip"],"vmArgs":["-Dsteam=true"],"other":{"value":15}}'
    Set-Content $path $config -Encoding ASCII
    function Invoke-TestAction($action) {
        & "$root\kit\AML.ps1" -Game $game.FullName -Action $action -InstallParent $root.FullName
    }
    $old="$root\AirshipsModLoader"
    New-Item -ItemType Directory "$old\mods","$old\config\example" | Out-Null
    Set-Content "$old\installation.txt" @($path,'0.1.0','unused')
    Set-Content "$old\config\example\prefs" 'saved'
    Set-Content "$old\mods\example.jar.off" 'disabled'
    $legacy=$config | ConvertFrom-Json
    $legacy.vmArgs+="-javaagent:$old\aml-loader.jar"
    $legacy | ConvertTo-Json | Set-Content $path -Encoding ASCII
    Invoke-TestAction Install
    if (!(Test-Path "$game\AML\mods\example.jar.off") -or
        (Get-Content "$game\AML\config\example\prefs") -ne 'saved' -or
        !(Test-Path "$old\mods\example.jar.off")) { throw 'Migration failed' }
    $first=Get-Content $path -Raw
    Invoke-TestAction Install
    if ((Get-Content $path -Raw) -cne $first) { throw 'Duplicate injection' }
    $homeDir="$game\AML"
    if ((Get-FileHash "$homeDir\README.md").Hash -ne (Get-FileHash "$root\kit\docs\players.md").Hash) {
        throw 'Missing offline reference'
    }
    if (!(Test-Path "$game\AML.cmd")) { throw 'Missing manager' }
    Move-Item -LiteralPath "$homeDir\mods\example.jar.off" -Destination "$root\disabled-fixture"
    Copy-Item "$out\hello.jar" "$homeDir\mods"
    Push-Location $homeDir
    try {
        & "$env:JAVA_HOME\bin\java.exe" "-Djava.awt.headless=true" -cp "$homeDir\aml-manager.jar;$root" ManagerTest $game.FullName $root.FullName "$root\preview.png" fixture
        if ($LASTEXITCODE) { throw 'Manager test failed' }
    } finally { Pop-Location }
    $state="$homeDir\installation.txt"
    $lines=Get-Content $state
    $lines[1]='0.1.6'
    Set-Content $state $lines -Encoding ASCII
    if ((& "$root\kit\Setup.ps1" -Game $game.FullName -Check).Button -ne 'Update to 0.1.7') { throw 'Upgrade not offered' }
    Invoke-TestAction Install
    if ((Get-Content $state)[1] -ne '0.1.7') { throw 'Update failed' }
    $lines[1]='0.1.8'
    Set-Content $state $lines -Encoding ASCII
    Invoke-TestAction Install
    if ((Get-Content $state)[1] -ne '0.1.8') { throw 'Downgrade' }
    $lines[1]='0.0.9'
    Set-Content $state $lines -Encoding ASCII
    $refused=$false
    try { Invoke-TestAction Install } catch { $refused=$true }
    if (!$refused) { throw 'Incompatible replacement' }
    $lines[1]='0.1.7'
    Set-Content $state $lines -Encoding ASCII
    Set-Content "$homeDir\aml-loader.jar" 'damaged'
    Set-Content $path $config -Encoding ASCII
    Invoke-TestAction Install
    if ((Get-FileHash "$homeDir\aml-loader.jar").Hash -ne (Get-FileHash "$root\kit\aml-loader.jar").Hash) { throw 'Repair failed' }
    Invoke-TestAction Safe
    Invoke-TestAction Normal
    Invoke-TestAction Disable
    Invoke-TestAction Install
    $changed=Get-Content $path -Raw | ConvertFrom-Json
    $changed.other.value=17
    $changed | ConvertTo-Json | Set-Content $path -Encoding ASCII
    & "$game\AML.cmd" -Action List
    if ($LASTEXITCODE) { throw 'Installed command failed' }
    Invoke-TestAction Uninstall
    if (Test-Path "$game\AML.cmd") { throw 'Manager entry not removed' }
    $result=Get-Content $path -Raw | ConvertFrom-Json
    if ($result.other.value -ne 17 -or $result.vmArgs.Count -ne 1 -or $result.vmArgs[0] -ne '-Dsteam=true' -or
        (Test-Path "$homeDir\aml-loader.jar")) { throw 'Uninstall failed' }
    Write-Host 'Installer tests passed'
} finally { [IO.Directory]::Delete($root.FullName,$true) }
