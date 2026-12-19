# Compiles everything in src and runs the automated rule, AI, geometry and
# full-game tests (GameTests + V6Tests). Exit code 1 on any failure.
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "scripts\Find-Jdk.ps1")
$jdk = Find-Jdk
$out = Join-Path $PSScriptRoot ("build\check-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $out -Force | Out-Null
$files = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot "src") -File -Filter *.java | ForEach-Object FullName)
if ($files.Count -eq 0) { throw "Java sources missing" }
& (Join-Path $jdk "bin\javac.exe") --release 17 -encoding UTF-8 -d $out $files
if ($LASTEXITCODE -ne 0) { throw "Compilation failed" }
& (Join-Path $jdk "bin\java.exe") -cp $out GameTests
if ($LASTEXITCODE -ne 0) { throw "Tests failed" }
Write-Output "Build output: $out"
