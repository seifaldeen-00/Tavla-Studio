param(
    [string]$EmsdkPath = (Join-Path $env:LOCALAPPDATA 'TavlaStudio\emsdk-3.1.64')
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$outputPath = Join-Path $projectRoot 'build\web\engine-tests.js'
$outputDirectory = Split-Path -Parent $outputPath

if (-not (Test-Path (Join-Path $EmsdkPath 'emsdk_env.bat'))) {
    throw "Emscripten SDK not found at '$EmsdkPath'. Install the pinned 3.1.64 SDK or pass -EmsdkPath."
}
New-Item -ItemType Directory -Force -Path $outputDirectory | Out-Null

$sdkForCmd = $EmsdkPath -replace '\\', '/'
$rootForCmd = $projectRoot -replace '\\', '/'
$outputForCmd = $outputPath -replace '\\', '/'
$commandLine = 'set EMSDK_QUIET=1 && call "' + $sdkForCmd + '/emsdk_env.bat" >nul && cd /d "' + $rootForCmd + '" && emcc -std=c11 -O2 -Wall -Wextra -Wpedantic -Isrc -sENVIRONMENT=node -sEXIT_RUNTIME=1 src/tests.c src/game.c src/rules.c src/board_layout.c src/computer.c -o "' + $outputForCmd + '" && node "' + $outputForCmd + '"'

& $env:ComSpec /d /c $commandLine
if ($LASTEXITCODE -ne 0) {
    throw "The WebAssembly engine tests failed (exit code $LASTEXITCODE)."
}
