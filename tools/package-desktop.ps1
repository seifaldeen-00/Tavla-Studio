param(
    [string]$RaylibPath = 'C:\raylib\raylib-5.5_win64_mingw-w64',
    [string]$OutputPath = 'dist\release'
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not [IO.Path]::IsPathRooted($OutputPath)) {
    $OutputPath = Join-Path $projectRoot $OutputPath
}
$OutputPath = [IO.Path]::GetFullPath($OutputPath)
$executable = Join-Path $projectRoot 'tavla.exe'
$raylibDll = Join-Path $projectRoot 'raylib.dll'
$raylibLicense = Join-Path $RaylibPath 'LICENSE'
$versionFile = Join-Path $projectRoot 'VERSION'

foreach ($requiredFile in @($executable, $raylibDll, $raylibLicense, $versionFile)) {
    if (-not (Test-Path $requiredFile -PathType Leaf)) {
        throw "Required release file not found: '$requiredFile'. Build the desktop target and verify the raylib path."
    }
}

$version = (Get-Content $versionFile -Raw).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') {
    throw "VERSION must contain a semantic version such as 0.1.0; found '$version'."
}

$stagingPath = Join-Path $projectRoot 'build\desktop-package'
if (Test-Path $stagingPath) {
    Remove-Item -LiteralPath $stagingPath -Recurse -Force
}
$licenseDirectory = Join-Path $stagingPath 'LICENSES'
New-Item -ItemType Directory -Force -Path $licenseDirectory, $OutputPath | Out-Null
Copy-Item $executable, $raylibDll -Destination $stagingPath -Force
Copy-Item $raylibLicense (Join-Path $licenseDirectory 'raylib-LICENSE.txt') -Force

$readme = @"
Tavla Studio $version — Windows x64

RUN
1. Extract this ZIP to a writable folder.
2. Double-click tavla.exe.

Windows 10 or 11 x64 is required. This is a portable, offline build; no
installer, account, internet connection, raylib SDK, or developer tools are
needed. raylib.dll is the included graphics runtime.

CONTROLS
- Click Roll to roll or select a checker, then choose a legal die option and
  highlighted destination.
- Click Undo to reverse your last move, Confirm Turn to end your turn, or Hint
  for a suggested legal move.
- In Human-vs-AI games, the AI explains its completed move and waits between
  checker steps. Escape clears a current checker selection.
- Settings changes the board theme. Royal Walnut is the default.

SETTINGS
The applied theme is stored at %APPDATA%\Tavla Studio\settings.dat. Existing
settings.dat preferences in the game folder are migrated on first launch.

NOTES
This release is a single-game build; online play, match scoring, saves/replay,
audio, and an installer are not included. The Tavla Studio project source
license has not yet been declared by the group; do not redistribute this
private presentation package publicly until that is resolved.

Third-party notices are in THIRD-PARTY-NOTICES.txt and LICENSES\.
"@
[IO.File]::WriteAllText((Join-Path $stagingPath 'README.txt'), $readme, (New-Object System.Text.UTF8Encoding($false)))

$notices = @"
Tavla Studio $version

raylib 5.5 is dynamically linked and its license is included at
LICENSES\raylib-LICENSE.txt.

The Tavla Studio project has not declared a source-code license. This
presentation package is for the project group; do not redistribute it
publicly until the group confirms the project's licensing.
"@
[IO.File]::WriteAllText((Join-Path $stagingPath 'THIRD-PARTY-NOTICES.txt'), $notices, (New-Object System.Text.UTF8Encoding($false)))

$archiveName = 'Tavla-Studio-Windows-x64.zip'
$archivePath = Join-Path $OutputPath $archiveName
Compress-Archive -Path (Join-Path $stagingPath '*') -DestinationPath $archivePath -Force
$archive = Get-Item $archivePath
$sha256 = (Get-FileHash $archivePath -Algorithm SHA256).Hash.ToLowerInvariant()
$checksum = "$sha256  $archiveName"
[IO.File]::WriteAllText((Join-Path $OutputPath 'SHA256SUMS.txt'), $checksum + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))

$manifest = [ordered]@{
    version = $version
    filename = $archiveName
    sizeBytes = $archive.Length
    sha256 = $sha256
}
$manifestJson = $manifest | ConvertTo-Json
[IO.File]::WriteAllText((Join-Path $OutputPath 'release.json'), $manifestJson + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))

Write-Output "Windows package: $archivePath"
Write-Output "Version: $version"
Write-Output "Size: $($archive.Length) bytes"
Write-Output "SHA-256: $sha256"
