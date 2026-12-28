# One-command native launcher for UtsavSetu (PostgreSQL + Spring Boot Backend + Next.js Frontend)
# Usage: .\scripts\start-dev.ps1

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $RepoRoot ".env"

if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $parts = $line -split "=", 2
            [System.Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), "Process")
        }
    }
    Write-Host "[1/3] Loaded .env (DB_URL=$env:DB_URL)"
}

if (-not $env:JAVA_HOME -or ($env:JAVA_HOME -notmatch 'jdk-2[1-9]|jdk-3[0-9]')) {
    $jdk = Get-ChildItem "C:\Program Files\Java\jdk-2*","C:\Program Files\Eclipse Adoptium\jdk-2*","C:\Program Files\Microsoft\jdk-2*" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match 'jdk-2[1-9]' } |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk) {
        $env:JAVA_HOME = $jdk
        $env:PATH = "$jdk\bin;$env:PATH"
        Write-Host "[0/3] Using JDK 21+: $jdk"
    }
}

# Start project-local PostgreSQL cluster on port 5433 if configured and not already listening
$DbPort = 5433
if ($env:DB_URL -match ":(\d+)/") {
    $DbPort = [int]$Matches[1]
}

$PgListening = $false
try {
    $tcp = New-Object System.Net.Sockets.TcpClient
    $tcp.Connect("127.0.0.1", $DbPort)
    $tcp.Close()
    $PgListening = $true
} catch {
    $PgListening = $false
}

$PgData = Join-Path $RepoRoot ".tools\pgdata"
if (-not $PgListening -and (Test-Path (Join-Path $PgData "PG_VERSION"))) {
    $PgExe = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\postgres.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
    if (-not $PgExe) {
        throw "postgres.exe not found under C:\Program Files\PostgreSQL\"
    }
    Write-Host "[1/3] Starting local PostgreSQL 18 on port $DbPort..."
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "Write-Host '=== PostgreSQL 18 (port $DbPort) ===' -ForegroundColor Cyan; & '$PgExe' -D '$PgData'" | Out-Null
    Start-Sleep -Seconds 3
} elseif ($PgListening) {
    Write-Host "[1/3] PostgreSQL already running on port $DbPort"
} else {
    Write-Host "[1/3] WARNING: Nothing listening on port $DbPort and .tools\pgdata not found. Run .\scripts\setup-local-db.ps1 first." -ForegroundColor Yellow
}

$BackendCmd = @"
Write-Host '=== Spring Boot Backend (http://localhost:8080) ===' -ForegroundColor Green
`$env:JAVA_HOME = '$env:JAVA_HOME'
`$env:DB_URL = '$env:DB_URL'
`$env:DB_USERNAME = '$env:DB_USERNAME'
`$env:DB_PASSWORD = '$env:DB_PASSWORD'
`$env:CORS_ALLOWED_ORIGINS = '$env:CORS_ALLOWED_ORIGINS'
`$env:PAYMENT_SANDBOX_MODE = '$env:PAYMENT_SANDBOX_MODE'
`$env:SEED_DEMO_DATA = '$env:SEED_DEMO_DATA'
Set-Location '$RepoRoot\backend'
.\mvnw.cmd spring-boot:run
"@

$FrontendCmd = @"
Write-Host '=== Unified Portal (http://localhost:3000) ===' -ForegroundColor Magenta
`$env:NEXT_PUBLIC_API_URL = '/api/v1'
`$env:BACKEND_INTERNAL_URL = 'http://127.0.0.1:8080'
Set-Location '$RepoRoot\frontend'
npm.cmd run dev
"@

Write-Host "[2/3] Starting Spring Boot backend (internal :8080)..."
Start-Process powershell -ArgumentList "-NoExit", "-Command", $BackendCmd | Out-Null

Write-Host "[3/3] Starting Next.js unified entrypoint (:3000)..."
Start-Process powershell -ArgumentList "-NoExit", "-Command", $FrontendCmd | Out-Null

Write-Host ""
Write-Host "Everything is accessible under a single origin (http://localhost:3000):" -ForegroundColor Green
Write-Host "  App / Portals : http://localhost:3000"
Write-Host "  API           : http://localhost:3000/api/v1"
Write-Host "  Swagger UI    : http://localhost:3000/swagger-ui.html"
Write-Host "  Health Check  : http://localhost:3000/actuator/health"
Write-Host ""
Write-Host "Demo logins: customer@demo.utsavsetu.example / Demo@1234 | admin@demo.utsavsetu.example / Admin@1234"
Write-Host "To stop everything, simply close those terminal windows."
