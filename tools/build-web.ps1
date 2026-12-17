param(
    [string]$EmsdkPath = (Join-Path $env:LOCALAPPDATA 'TavlaStudio\emsdk-3.1.64'),
    [string]$RaylibSource = (Join-Path $env:LOCALAPPDATA 'TavlaStudio\raylib-5.5'),
    [string]$MakePath = 'C:\WinLibs\mingw64\bin\mingw32-make.exe',
    [string]$OutputPath = 'dist\web'
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not (Test-Path (Join-Path $EmsdkPath 'emsdk_env.bat'))) {
    throw "Emscripten SDK not found at '$EmsdkPath'. Install the pinned 3.1.64 SDK or pass -EmsdkPath."
}
if (-not (Test-Path (Join-Path $RaylibSource 'src\Makefile'))) {
    throw "raylib 5.5 sources not found at '$RaylibSource'. Pass -RaylibSource to the pinned source tree."
}
if (-not (Test-Path $MakePath)) {
    throw "mingw32-make not found at '$MakePath'. Pass -MakePath to the installed make executable."
}

if (-not [IO.Path]::IsPathRooted($OutputPath)) {
    $OutputPath = Join-Path $projectRoot $OutputPath
}
$OutputPath = [IO.Path]::GetFullPath($OutputPath)
$buildPath = Join-Path $projectRoot 'build\web'
$raylibLibraryPath = Join-Path $buildPath 'raylib-web'
$raylibBuildSource = Join-Path $buildPath 'raylib-source'
$raylibBuildSrc = Join-Path $raylibBuildSource 'src'
$playOutputPath = Join-Path $OutputPath 'play'
New-Item -ItemType Directory -Force -Path $raylibLibraryPath, $playOutputPath | Out-Null

if (Test-Path $raylibBuildSource) {
    Remove-Item -LiteralPath $raylibBuildSource -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $raylibBuildSrc | Out-Null
Copy-Item (Join-Path $RaylibSource 'src\*') $raylibBuildSrc -Recurse -Force

$raylibGlPath = Join-Path $raylibBuildSrc 'rlgl.h'
$raylibGl = [IO.File]::ReadAllText($raylibGlPath)
$lineEnding = if ($raylibGl.Contains("`r`n")) { "`r`n" } else { "`n" }
$normalAttributeInit = '        glEnableVertexAttribArray\(RLGL\.State\.currentShaderLocs\[RL_SHADER_LOC_VERTEX_NORMAL\]\);\r?\n        glVertexAttribPointer\(RLGL\.State\.currentShaderLocs\[RL_SHADER_LOC_VERTEX_NORMAL\], 3, GL_FLOAT, 0, 0, 0\);'
$normalAttributeInitReplacement = @(
    '        if (RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL] >= 0)'
    '        {'
    '            glEnableVertexAttribArray(RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL]);'
    '            glVertexAttribPointer(RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL], 3, GL_FLOAT, 0, 0, 0);'
    '        }'
) -join $lineEnding
$normalAttributeDraw = '                glVertexAttribPointer\(RLGL\.State\.currentShaderLocs\[RL_SHADER_LOC_VERTEX_NORMAL\], 3, GL_FLOAT, 0, 0, 0\);\r?\n                glEnableVertexAttribArray\(RLGL\.State\.currentShaderLocs\[RL_SHADER_LOC_VERTEX_NORMAL\]\);'
$normalAttributeDrawReplacement = @(
    '                if (RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL] >= 0)'
    '                {'
    '                    glVertexAttribPointer(RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL], 3, GL_FLOAT, 0, 0, 0);'
    '                    glEnableVertexAttribArray(RLGL.State.currentShaderLocs[RL_SHADER_LOC_VERTEX_NORMAL]);'
    '                }'
) -join $lineEnding
# raylib 5.5's GLES2 shader omits normals, so its -1 attribute location must be skipped.
$initRegex = [regex]::new($normalAttributeInit)
$drawRegex = [regex]::new($normalAttributeDraw)
if ($initRegex.Matches($raylibGl).Count -ne 1 -or $drawRegex.Matches($raylibGl).Count -ne 1) {
    throw "The optional WebGL attribute guard did not match the raylib 5.5 sources at '$RaylibSource'."
}
$patchedRaylibGl = $initRegex.Replace($raylibGl, $normalAttributeInitReplacement, 1)
$patchedRaylibGl = $drawRegex.Replace($patchedRaylibGl, $normalAttributeDrawReplacement, 1)
[IO.File]::WriteAllText($raylibGlPath, $patchedRaylibGl, (New-Object System.Text.UTF8Encoding($false)))

$sdkForCmd = $EmsdkPath -replace '\\', '/'
$raylibForCmd = $RaylibSource -replace '\\', '/'
$raylibBuildForCmd = $raylibBuildSource -replace '\\', '/'
$makeForCmd = $MakePath -replace '\\', '/'
$libraryForCmd = $raylibLibraryPath -replace '\\', '/'
$projectForCmd = $projectRoot -replace '\\', '/'
$outputForCmd = $playOutputPath -replace '\\', '/'

function Invoke-CommandLine([string]$CommandLine, [string]$FailureMessage) {
    & $env:ComSpec /d /c $CommandLine
    if ($LASTEXITCODE -ne 0) {
        throw "$FailureMessage (exit code $LASTEXITCODE)."
    }
}

$raylibCommand = 'set EMSDK_QUIET=1 && call "' + $sdkForCmd + '/emsdk_env.bat" >nul && "' + $makeForCmd + '" -C "' + $raylibBuildForCmd + '/src" PLATFORM=PLATFORM_WEB EMSDK_PATH="' + $sdkForCmd + '" NODE_PATH="' + $sdkForCmd + '/node/18.20.3_64bit/bin" RAYLIB_RELEASE_PATH="' + $libraryForCmd + '" RAYLIB_MODULE_AUDIO=FALSE clean && "' + $makeForCmd + '" -C "' + $raylibBuildForCmd + '/src" PLATFORM=PLATFORM_WEB EMSDK_PATH="' + $sdkForCmd + '" NODE_PATH="' + $sdkForCmd + '/node/18.20.3_64bit/bin" RAYLIB_RELEASE_PATH="' + $libraryForCmd + '" RAYLIB_MODULE_AUDIO=FALSE'
Invoke-CommandLine $raylibCommand 'Building the separate WebGL raylib library failed'

Copy-Item (Join-Path $projectRoot 'web\index.html') $OutputPath -Force
Copy-Item (Join-Path $projectRoot 'web\site.css') $OutputPath -Force
Copy-Item (Join-Path $projectRoot 'web\site.js') $OutputPath -Force
Copy-Item (Join-Path $projectRoot 'web\favicon.svg') $OutputPath -Force
Copy-Item (Join-Path $projectRoot 'web\play\play.css') $playOutputPath -Force
Copy-Item (Join-Path $projectRoot 'web\play\play.js') $playOutputPath -Force

$releasePath = Join-Path $projectRoot 'dist\release'
$desktopArchive = Join-Path $releasePath 'Tavla-Studio-Windows-x64.zip'
$releaseManifest = Join-Path $releasePath 'release.json'
$downloadPath = Join-Path $OutputPath 'downloads'
if (-not (Test-Path $desktopArchive -PathType Leaf) -or
    -not (Test-Path $releaseManifest -PathType Leaf)) {
    throw "The Windows ZIP and release manifest are required before building the complete website."
}
New-Item -ItemType Directory -Force -Path $downloadPath | Out-Null
Copy-Item $desktopArchive, $releaseManifest, (Join-Path $releasePath 'SHA256SUMS.txt') $downloadPath -Force

$emccCommand = 'set EMSDK_QUIET=1 && call "' + $sdkForCmd + '/emsdk_env.bat" >nul && cd /d "' + $projectForCmd + '" && emcc -std=c11 -O2 -Wall -Wextra -Wpedantic -DPLATFORM_WEB -DGRAPHICS_API_OPENGL_ES2 -I"' + $raylibForCmd + '/src" -Isrc src/main.c src/game.c src/rules.c src/themes.c src/board_layout.c src/computer.c -L"' + $libraryForCmd + '" -lraylib -sUSE_GLFW=3 -sUSE_WEBGL2=1 -sALLOW_MEMORY_GROWTH=1 -sEXIT_RUNTIME=0 -sEXPORTED_FUNCTIONS=_main,_tavlaWebSetTheme,_tavlaWebStartGame,_tavlaWebSetPaused -sEXPORTED_RUNTIME_METHODS=ccall --shell-file web/play/index.html -o "' + $outputForCmd + '/index.html"'
Invoke-CommandLine $emccCommand 'Compiling Tavla Studio for WebAssembly failed'

Write-Output "Web build created at '$OutputPath'. Serve this folder over HTTP; do not open index.html as a file."
