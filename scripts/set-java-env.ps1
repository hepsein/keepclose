# Set JAVA_HOME for current PowerShell session (Windows)
# Run: . .\scripts\set-java-env.ps1

function Find-Jdk {
    # Preferred: JDK 21 (LTS, compatible with Kotlin 2.x and Gradle 8.x)
    # Fallback: JDK 17 (LTS)
    # NOTE: JDK 25 is NOT supported by Kotlin compiler (2.0/2.1) - do not use it

    $searchPatterns = @(
        "C:\Program Files\Eclipse Adoptium\jdk-21*",
        "C:\Program Files\Java\jdk-21*",
        "C:\Program Files\Microsoft\jdk-21*",
        "C:\Program Files\Amazon Corretto\jdk21*",
        "$env:LOCALAPPDATA\Programs\Eclipse Adoptium\jdk-21*",
        "C:\Program Files\Eclipse Adoptium\jdk-17*",
        "C:\Program Files\Java\jdk-17*",
        "C:\Program Files\Microsoft\jdk-17*",
        "C:\Program Files\Amazon Corretto\jdk17*",
        "$env:LOCALAPPDATA\Programs\Eclipse Adoptium\jdk-17*"
    )

    foreach ($pattern in $searchPatterns) {
        $dirs = Get-Item $pattern -ErrorAction SilentlyContinue
        if ($dirs) {
            $dir = $dirs | Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if ($dir -and (Test-Path "$($dir.FullName)\bin\java.exe")) {
                return $dir.FullName
            }
        }
    }

    # Broad search in common roots
    $roots = @("C:\Program Files\Eclipse Adoptium", "C:\Program Files\Java", "C:\Program Files\Microsoft", "C:\Program Files\Amazon Corretto")
    foreach ($root in $roots) {
        if (-not (Test-Path $root)) { continue }
        $dir = Get-ChildItem $root -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match "jdk-?(17|21)" -and (Test-Path "$($_.FullName)\bin\java.exe") } |
            Sort-Object { if ($_.Name -match "21") { 0 } else { 1 } }, LastWriteTime -Descending |
            Select-Object -First 1
        if ($dir) { return $dir.FullName }
    }

    return $null
}

$found = Find-Jdk

if ($found) {
    $env:JAVA_HOME = $found
    # Put JDK 21 first in PATH, remove JDK 25 if present
    $cleanPath = ($env:Path -split ";" | Where-Object { $_ -notmatch "jdk-25" }) -join ";"
    $env:Path = "$env:JAVA_HOME\bin;$cleanPath"
    Write-Host "JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Green
    & java -version
} else {
    Write-Host "Aucun JDK 17/21 trouve." -ForegroundColor Yellow
    Write-Host "IMPORTANT: JDK 25 n'est PAS compatible avec Kotlin 2.x. Installez JDK 21:" -ForegroundColor Yellow
    Write-Host "  winget install EclipseAdoptium.Temurin.21.JDK" -ForegroundColor Cyan
    Write-Host "Puis relancez ce script." -ForegroundColor Yellow
}
