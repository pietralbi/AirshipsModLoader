$ErrorActionPreference='Stop'
. "$PSScriptRoot\..\installer\steam.ps1"
$script:requests=0
$script:running=$true
function Test-AirshipsRunning { return $script:running }
function Start-Process {
    param($FilePath)
    if ($FilePath -ne 'steam://rungameid/342560') { throw 'Incorrect Steam app' }
    $script:requests++
    $script:running=$true
}
if ((Start-AirshipsGame) -ne 'Airships is already running.' -or $script:requests) { throw 'Running game launched again' }
$script:running=$false
$other=[PowerShell]::Create()
try {
    [void]$other.AddScript({
        $gate=[Threading.Mutex]::new($true,'Local\AirshipsModLoader-Launch-342560')
        try { $args[0].Set() | Out-Null; [void]$args[1].WaitOne(10000) }
        finally { $gate.ReleaseMutex(); $gate.Dispose() }
    })
    $ready=[Threading.ManualResetEvent]::new($false)
    $release=[Threading.ManualResetEvent]::new($false)
    [void]$other.AddArgument($ready).AddArgument($release)
    $pending=$other.BeginInvoke()
    if (!$ready.WaitOne(5000)) { throw 'Second manager did not start' }
    if ((Start-AirshipsGame) -ne 'A launch is already in progress.' -or $script:requests) { throw 'Concurrent launch' }
} finally {
    [void]$release.Set()
    $other.EndInvoke($pending)
    $other.Dispose()
    $ready.Dispose()
    $release.Dispose()
}
if ((Start-AirshipsGame) -ne 'Airships is running.' -or $script:requests -ne 1) { throw 'Expected one request' }
if ((Start-AirshipsGame) -ne 'Airships is already running.' -or $script:requests -ne 1) { throw 'Duplicate request' }
Write-Host 'Launch guard tests passed'
