# Airships Steam app 342560. Read only the library and install path fields.
function Find-AirshipsGame {
    param([string]$Game, [string[]]$SteamRoots)
    if ($Game) {
        $path = (Resolve-Path -LiteralPath $Game).Path
        if (!(Test-Path -LiteralPath (Join-Path $path 'Airships.json') -PathType Leaf)) {
            throw "Airships.json is missing from '$path'. Pass -Game with the game directory."
        }
        return $path
    }
    if (!$SteamRoots) {
        $SteamRoots = @(
            foreach ($key in 'HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam') {
                try {
                    $steam = Get-ItemProperty -LiteralPath $key -ErrorAction Stop
                    $steam.SteamPath
                    $steam.InstallPath
                } catch { continue }
            }
            "${env:ProgramFiles(x86)}\Steam"
            "$env:ProgramFiles\Steam"
        )
    }
    $libraries = @(
        foreach ($root in $SteamRoots) {
            if (!$root) { continue }
            $root
            $vdf = Join-Path $root 'steamapps\libraryfolders.vdf'
            foreach ($line in (Get-Content -LiteralPath $vdf -Encoding UTF8 -ErrorAction SilentlyContinue)) {
                if ($line -match '^\s*"(?:path|\d+)"\s+"([^"]+)"') {
                    $library = $Matches[1].Replace('\\','\')
                    if ($library -match '^[A-Za-z]:[\\/]') { $library }
                }
            }
        }
    )
    foreach ($library in ($libraries | Select-Object -Unique)) {
        $apps = Join-Path $library 'steamapps'
        $manifest = Join-Path $apps 'appmanifest_342560.acf'
        $folder = 'Airships Conquer the Skies'
        if ((Get-Content -Raw -LiteralPath $manifest -Encoding UTF8 -ErrorAction SilentlyContinue) -match '"installdir"\s+"([^"\\/]+)"') {
            $folder = $Matches[1]
        }
        $candidate = Join-Path $apps "common\$folder"
        if (Test-Path -LiteralPath (Join-Path $candidate 'Airships.json') -PathType Leaf) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    throw 'Airships was not found. In Steam, browse local files and pass the folder to AML.cmd -Game "path".'
}
