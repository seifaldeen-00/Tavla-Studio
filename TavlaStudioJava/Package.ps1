# Builds the offline Windows release on Windows with jpackage:
#   release\TavlaStudio-Windows-<VERSION>.zip, its .sha256 and release.json
# The ZIP holds TavlaStudio\TavlaStudio.exe, app\ and runtime\ (no Java install needed).
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "scripts\Find-Jdk.ps1")
$project = $PSScriptRoot
$jdk = Find-Jdk
$version = (Get-Content -LiteralPath (Join-Path $project "VERSION") -Raw).Trim()
$classes = Join-Path $project "build\package\classes"
$stage = Join-Path $project "build\package\stage"
$appImage = Join-Path $project "build\package\image"
$release = Join-Path $project "release"

Remove-Item -LiteralPath $classes, $stage, $appImage -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $classes, $stage, $appImage, $release -Force | Out-Null

& (Join-Path $jdk "bin\javac.exe") --release 17 -encoding UTF-8 -d $classes (Get-GameSources $project)
if ($LASTEXITCODE -ne 0) { throw "Compilation failed" }
$jarFile = Join-Path $stage "TavlaStudio.jar"
& (Join-Path $jdk "bin\jar.exe") --create --file $jarFile --main-class TavlaStudio -C $classes .
if ($LASTEXITCODE -ne 0) { throw "JAR creation failed" }

# jdeps reports java.base + java.desktop; jdk.charsets and jdk.localedata keep
# non-English Windows locales working. This trims the runtime from ~135 MB.
& (Join-Path $jdk "bin\jpackage.exe") --type app-image --dest $appImage --name TavlaStudio `
    --app-version $version --input $stage --main-jar TavlaStudio.jar --main-class TavlaStudio `
    --add-modules "java.base,java.desktop,jdk.charsets,jdk.localedata" `
    --description "Tavla Studio (Java Swing backgammon)" --vendor "Tavla Studio"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }

# Smoke check: the launcher and runtime must exist.
foreach ($p in "TavlaStudio\TavlaStudio.exe", "TavlaStudio\app\TavlaStudio.jar", "TavlaStudio\runtime\bin\java.dll") {
    if (-not (Test-Path -LiteralPath (Join-Path $appImage $p))) { throw "Missing $p in app-image" }
}

# Zip with forward-slash entry names (Compress-Archive in PowerShell 5.1 writes
# backslashes, which some unzip tools treat as part of the file name).
$name = "TavlaStudio-Windows-$version.zip"
$zip = Join-Path $release $name
Remove-Item -LiteralPath $zip, ($zip + ".sha256") -Force -ErrorAction SilentlyContinue
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::Open($zip, "Create")
try {
    $root = (Resolve-Path -LiteralPath $appImage).Path.TrimEnd("\") + "\"
    Get-ChildItem -LiteralPath (Join-Path $appImage "TavlaStudio") -Recurse -File | ForEach-Object {
        $entry = $_.FullName.Substring($root.Length).Replace("\", "/")
        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $_.FullName, $entry, "Optimal")
    }
} finally { $archive.Dispose() }

$hash = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLower()
$size = (Get-Item -LiteralPath $zip).Length
Set-Content -LiteralPath ($zip + ".sha256") -Value ($hash + "  " + $name) -Encoding ASCII
$json = [ordered]@{ version = $version; filename = $name; sizeBytes = $size; sha256 = $hash; checksumFile = "$name.sha256" }
$json | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $release "release.json") -Encoding ASCII
Write-Output "VERSION=$version"
Write-Output "ZIP=$zip"
Write-Output "SIZE=$size"
Write-Output "SHA256=$hash"
Write-Output "Next: extract the ZIP to a new folder and run TavlaStudio\TavlaStudio.exe"
