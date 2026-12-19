# Compiles and starts Tavla Studio (Java Swing) from source.
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "scripts\Find-Jdk.ps1")
$jdk = Find-Jdk
$out = Join-Path $PSScriptRoot "build\run"
Remove-Item -LiteralPath $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $out -Force | Out-Null
& (Join-Path $jdk "bin\javac.exe") --release 17 -encoding UTF-8 -d $out (Get-GameSources $PSScriptRoot)
if ($LASTEXITCODE -ne 0) { throw "Compilation failed" }
& (Join-Path $jdk "bin\java.exe") -cp $out TavlaStudio
