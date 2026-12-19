# Builds the deployable static site into web\target\site (Windows).
# Requires a JDK 17+ and Maven on PATH (only for this web module).
$ErrorActionPreference = "Stop"
Push-Location $PSScriptRoot
try {
    & mvn -B -q package
    if ($LASTEXITCODE -ne 0) { throw "Maven/TeaVM build failed" }
    Copy-Item -Path (Join-Path $PSScriptRoot "site\*") -Destination (Join-Path $PSScriptRoot "target\site") -Recurse -Force
    $rel = Join-Path $PSScriptRoot "..\release"
    $dl = Join-Path $PSScriptRoot "target\site\downloads"
    Remove-Item -Recurse -Force $dl -ErrorAction SilentlyContinue
    $relJson = Join-Path $rel "release.json"
    $info = $null
    if (Test-Path $relJson) { $info = Get-Content $relJson -Raw | ConvertFrom-Json }
    if ($info -and (Test-Path (Join-Path $rel $info.filename))) {
        $zip = Join-Path $rel $info.filename
        $got = (Get-FileHash -Algorithm SHA256 $zip).Hash.ToLower()
        if ($got -ne $info.sha256) { throw "Checksum mismatch for $($info.filename); download left disabled" }
        New-Item -ItemType Directory -Force -Path $dl | Out-Null
        Copy-Item $relJson, $zip, ($zip + ".sha256") -Destination $dl
        Write-Output ("Download published: " + $info.filename + " (" + $got + ")")
    } else {
        Write-Output "No complete release in ..\release (release.json + ZIP): Windows download stays disabled"
    }
    Write-Output ("Site ready: " + (Join-Path $PSScriptRoot "target\site"))
} finally {
    Pop-Location
}
