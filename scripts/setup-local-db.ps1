# Native local PostgreSQL 18 cluster bootstrap (no Docker required, does not modify existing system PostgreSQL)
param(
    [int]$Port = 5433,
    [string]$DbName = "utsavsetu",
    [string]$DbUser = "utsavsetu"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$PgBin = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\initdb.exe" -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty DirectoryName
if (-not $PgBin) {
    throw "PostgreSQL installation not found under C:\Program Files\PostgreSQL\. Install PostgreSQL 16/18+ and re-run."
}

$PgData = Join-Path $RepoRoot ".tools\pgdata"
if (-not (Test-Path (Join-Path $PgData "PG_VERSION"))) {
    New-Item -ItemType Directory -Force -Path (Split-Path $PgData) | Out-Null
    & (Join-Path $PgBin "initdb.exe") -D $PgData -U $DbUser --encoding=UTF8 --locale=C -A trust
    Add-Content -Path (Join-Path $PgData "postgresql.conf") -Value "`nport = $Port`nlisten_addresses = '127.0.0.1'`n"
    Write-Host "Initialized local PostgreSQL cluster at $PgData on port $Port"
} else {
    Write-Host "Local PostgreSQL cluster already exists at $PgData"
}

Write-Host "To start PostgreSQL natively:"
Write-Host "  `"$PgBin\postgres.exe`" -D `"$PgData`""
Write-Host "Then create the database once:"
Write-Host "  `"$PgBin\psql.exe`" -h 127.0.0.1 -p $Port -U $DbUser -d postgres -c `"CREATE DATABASE $DbName;`""
