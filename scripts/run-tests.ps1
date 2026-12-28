# Run native backend & frontend verification suites (no Docker required)
$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot

if (-not $env:JAVA_HOME -or ($env:JAVA_HOME -notmatch 'jdk-2[1-9]|jdk-3[0-9]')) {
    $jdk = Get-ChildItem "C:\Program Files\Java\jdk-2*","C:\Program Files\Eclipse Adoptium\jdk-2*","C:\Program Files\Microsoft\jdk-2*" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match 'jdk-2[1-9]' } |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk) {
        $env:JAVA_HOME = $jdk
        $env:PATH = "$jdk\bin;$env:PATH"
    }
}

Write-Host "==> Running Backend Maven Wrapper Tests (JAVA_HOME=$env:JAVA_HOME)..."
Push-Location (Join-Path $RepoRoot "backend")
.\mvnw.cmd -B test
if ($LASTEXITCODE -ne 0) { throw "Backend tests failed." }
Pop-Location

Write-Host "==> Running Frontend TypeScript Check..."
Push-Location (Join-Path $RepoRoot "frontend")
npm.cmd run typecheck
if ($LASTEXITCODE -ne 0) { throw "Frontend typecheck failed." }
Write-Host "==> Running Frontend Production Build..."
npm.cmd run build
if ($LASTEXITCODE -ne 0) { throw "Frontend build failed." }
Pop-Location

Write-Host "==> All native checks passed."
