<#
.SYNOPSIS
    Loads PulsePort demo data into a local database (M4.4).

.DESCRIPTION
    2 gyms, 3 branches, plans, 30 members and 30 days of activity, for frontend development and
    demos. All demo accounts use the password Demo@Pulse2026. Running it again changes nothing.
    Runs the backend once with the dev profile and stops. The backend refuses to load demo data
    when the prod profile is active.

    Start the database first, e.g. "docker compose up -d db". Uses DATABASE_URL,
    DATABASE_USERNAME and DATABASE_PASSWORD when set; otherwise the dev defaults.

.EXAMPLE
    .\scripts\seed-demo.ps1
#>
$ErrorActionPreference = 'Stop'
if ($env:SPRING_PROFILES_ACTIVE -eq 'prod') {
    Write-Error 'Refusing to load demo data with SPRING_PROFILES_ACTIVE=prod'
    exit 1
}
Push-Location (Join-Path $PSScriptRoot '..\backend')
try {
    & .\mvnw.cmd -q spring-boot:run `
        '-Dspring-boot.run.profiles=dev' `
        '-Dspring-boot.run.arguments=--pulseport.seed-demo=true --pulseport.seed-demo-exit=true --server.port=0'
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
