<#
.SYNOPSIS
    PulsePort smoke test: health, Platform Admin login and the platform dashboard.

.DESCRIPTION
    Runs against a deployed backend (or a local one). Exits with code 0 when every check passes and
    1 otherwise. Works in Windows PowerShell 5.1 and PowerShell 7.

    The password is read from the PULSEPORT_SMOKE_PASSWORD environment variable or prompted for;
    it is never echoed. If the account still has its initial password (mustChangePassword), pass
    -ChangePassword to set a new one (prompted for, or PULSEPORT_SMOKE_NEW_PASSWORD).

.EXAMPLE
    .\scripts\smoke-test.ps1 -BaseUrl https://pulseport-api-staging.onrender.com -Email admin@pulseport.com

.EXAMPLE
    .\scripts\smoke-test.ps1 -BaseUrl http://localhost:8080 -Email admin@pulseport.com -ChangePassword
#>
param(
    [Parameter(Mandatory = $true)] [string] $BaseUrl,
    [Parameter(Mandatory = $true)] [string] $Email,
    [switch] $ChangePassword,
    # Render free instances sleep when idle; the first request can take about a minute.
    [int] $WarmUpSeconds = 120
)

$ErrorActionPreference = 'Stop'
$BaseUrl = $BaseUrl.TrimEnd('/')
$script:failures = 0

function Read-Secret([string] $envName, [string] $prompt) {
    $value = [Environment]::GetEnvironmentVariable($envName)
    if ($value) { return $value }
    $secure = Read-Host -Prompt $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

# Returns @{ Status = <int>; Body = <object or $null> } and never throws on HTTP errors.
function Invoke-Api([string] $method, [string] $path, $body = $null, [string] $token = $null) {
    $headers = @{ Accept = 'application/json' }
    if ($token) { $headers.Authorization = "Bearer $token" }
    $params = @{ Uri = "$BaseUrl$path"; Method = $method; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 60 }
    if ($null -ne $body) {
        $params.Body = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Compress))
        $params.ContentType = 'application/json; charset=utf-8'
    }
    try {
        $response = Invoke-WebRequest @params
        $status = [int] $response.StatusCode
        $content = $response.Content
    } catch {
        $httpResponse = $_.Exception.Response
        if ($null -eq $httpResponse) { return @{ Status = 0; Body = $null; Error = $_.Exception.Message } }
        $status = [int] $httpResponse.StatusCode
        $content = $null
        if ($_.ErrorDetails -and $_.ErrorDetails.Message) {
            $content = $_.ErrorDetails.Message
        } else {
            try {
                $reader = New-Object IO.StreamReader($httpResponse.GetResponseStream())
                $content = $reader.ReadToEnd()
            } catch { }
        }
    }
    $parsed = $null
    if ($content) { try { $parsed = $content | ConvertFrom-Json } catch { } }
    return @{ Status = $status; Body = $parsed }
}

function Pass([string] $message) { Write-Host "[PASS] $message" -ForegroundColor Green }
function Fail([string] $message, $result = $null) {
    $script:failures++
    $detail = ''
    if ($result -and $result.Body) {
        $detail = " (HTTP $($result.Status), errorCode=$($result.Body.errorCode), requestId=$($result.Body.requestId))"
    } elseif ($result) {
        $detail = " (HTTP $($result.Status)) $($result.Error)"
    }
    Write-Host "[FAIL] $message$detail" -ForegroundColor Red
}

Write-Host "PulsePort smoke test against $BaseUrl"

# 1. Health (no database access); retried while a sleeping instance wakes up
$deadline = (Get-Date).AddSeconds($WarmUpSeconds)
do {
    $health = Invoke-Api GET '/api/v1/health'
    if ($health.Status -eq 200) { break }
    Start-Sleep -Seconds 5
} while ((Get-Date) -lt $deadline)
if ($health.Status -eq 200 -and $health.Body.status -eq 'UP') { Pass 'GET /api/v1/health is UP' }
else { Fail 'GET /api/v1/health' $health; exit 1 }

# 2. Login
$password = Read-Secret 'PULSEPORT_SMOKE_PASSWORD' "Password for $Email"
$login = Invoke-Api POST '/api/v1/auth/login' @{ identifier = $Email; password = $password }
if ($login.Status -ne 200 -or -not $login.Body.success -or -not $login.Body.data.accessToken) {
    Fail 'POST /api/v1/auth/login' $login
    exit 1
}
Pass "POST /api/v1/auth/login as $($login.Body.data.user.role)"
$token = $login.Body.data.accessToken

# 3. First login: the initial password must be changed before anything else works
if ($login.Body.data.mustChangePassword) {
    if (-not $ChangePassword) {
        Fail 'The account still has its initial password. Run again with -ChangePassword to set a new one.'
        exit 1
    }
    $newPassword = Read-Secret 'PULSEPORT_SMOKE_NEW_PASSWORD' 'New password (at least 8 characters)'
    $change = Invoke-Api POST '/api/v1/auth/change-password' @{ currentPassword = $password; newPassword = $newPassword } $token
    if ($change.Status -eq 200 -and $change.Body.data.accessToken) {
        Pass 'POST /api/v1/auth/change-password'
        $token = $change.Body.data.accessToken
    } else {
        Fail 'POST /api/v1/auth/change-password' $change
        exit 1
    }
}

# 4. Platform dashboard (needs a PLATFORM_ADMIN token and the database)
$dashboard = Invoke-Api GET '/api/v1/platform/dashboard' $null $token
if ($dashboard.Status -eq 200 -and $dashboard.Body.success) {
    Pass "GET /api/v1/platform/dashboard (totalGyms=$($dashboard.Body.data.totalGyms))"
} else {
    Fail 'GET /api/v1/platform/dashboard' $dashboard
}

# 5. API docs must not be public in production (informational for local dev)
$docs = Invoke-Api GET '/v3/api-docs'
if ($docs.Status -eq 200) {
    Write-Host '[INFO] /v3/api-docs is enabled (expected only in the dev profile)' -ForegroundColor Yellow
} else {
    Pass '/v3/api-docs is not exposed'
}

if ($script:failures -gt 0) {
    Write-Host "$($script:failures) check(s) failed" -ForegroundColor Red
    exit 1
}
Write-Host 'All smoke checks passed' -ForegroundColor Green
exit 0
