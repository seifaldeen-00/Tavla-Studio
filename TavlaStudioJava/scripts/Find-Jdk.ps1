# Dot-sourced by Run.ps1, Test.ps1 and Package.ps1.
# Finds a JDK 17 or newer: $env:JDK17, then $env:JAVA_HOME, then javac on PATH,
# then the usual install folders. Paths with spaces are fine.
function Find-Jdk {
    $candidates = @()
    if ($env:JDK17) { $candidates += $env:JDK17 }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    $onPath = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($onPath) { $candidates += (Split-Path (Split-Path $onPath.Source -Parent) -Parent) }
    $roots = "C:\Program Files\Microsoft", "C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium", "C:\Program Files\Zulu"
    $roots = @($roots | Where-Object { Test-Path -LiteralPath $_ })
    if ($roots.Count -gt 0) {
        $candidates += @(Get-ChildItem -LiteralPath $roots -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match "jdk" } | Sort-Object Name -Descending | ForEach-Object FullName)
    }
    foreach ($c in $candidates) {
        $javac = Join-Path $c "bin\javac.exe"
        if (-not (Test-Path -LiteralPath $javac)) { continue }
        $v = (& $javac -version 2>&1 | Out-String)
        if ($v -match "javac (\d+)") { if ([int]$Matches[1] -ge 17) { return $c } }
    }
    throw "No JDK 17+ found. Install one (for example Microsoft Build of OpenJDK 17) or set JDK17 to its folder."
}

# Game sources only: tests, fixtures and tools are left out of the release.
function Get-GameSources([string]$project) {
    @(Get-ChildItem -LiteralPath (Join-Path $project "src") -File -Filter *.java |
        Where-Object { $_.BaseName -notin @("GameTests", "V6Tests", "Fixtures") } | ForEach-Object FullName)
}
