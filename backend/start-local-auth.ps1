[CmdletBinding()]
param([ValidateRange(1024,65535)][int]$Port = 8080, [switch]$SyntheticAccounts)

$ErrorActionPreference = 'Stop'
if (-not $SyntheticAccounts) { throw 'Explicit synthetic-account acknowledgement is required: use -SyntheticAccounts. Do not use real customer contacts.' }
$localAuthSettings = @{
    SPRING_PROFILES_ACTIVE = 'dev'
    SERVER_ADDRESS = '127.0.0.1'
    SERVER_PORT = "$Port"
    DB_URL = 'jdbc:mysql://127.0.0.1:3306/zaylope?allowPublicKeyRetrieval=true&sslMode=DISABLED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'
    SPRING_FLYWAY_ENABLED = 'false'
    APP_CORS_ALLOWED_ORIGIN = 'http://localhost:5173'
    APPLICANT_SESSION_SECURE_COOKIE = 'false'
    MOBILE_OTP_ENABLED = 'true'
    EMAIL_OTP_ENABLED = 'true'
    OTP_MOCK_DELIVERY = 'true'
    APP_VERIFICATION_MOCK_DELIVERY = 'true'
    OTP_MOCK_CONSOLE_ENABLED = 'true'
    OTP_MOCK_LOCAL_APPLICATION = 'true'
    OTP_MOCK_SYNTHETIC_ACCOUNTS = 'true'
    PASSWORD_CREATION_ENABLED = 'true'
    PASSWORD_LOGIN_ENABLED = 'true'
    PASSWORD_RECOVERY_ENABLED = 'true'
}
$savedLocalAuthEnvironment = @{}
foreach ($name in @($localAuthSettings.Keys) + @('BANK_ENCRYPTION_KEY', 'DB_USERNAME')) {
    $savedLocalAuthEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
try {
    foreach ($name in $localAuthSettings.Keys) { [Environment]::SetEnvironmentVariable($name, $localAuthSettings[$name], 'Process') }
    if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) { $env:DB_USERNAME = [Environment]::GetEnvironmentVariable('DB_USERNAME', 'User') }
    if ([string]::IsNullOrWhiteSpace($env:BANK_ENCRYPTION_KEY)) { $env:BANK_ENCRYPTION_KEY = [Environment]::GetEnvironmentVariable('BANK_ENCRYPTION_KEY', 'User') }
    if ([string]::IsNullOrWhiteSpace($env:BANK_ENCRYPTION_KEY)) {
        $originalKey = Read-Host 'Original BANK_ENCRYPTION_KEY for existing bank records (never generate a replacement)' -AsSecureString
        $originalKeyPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($originalKey)
        try { $env:BANK_ENCRYPTION_KEY = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($originalKeyPointer) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($originalKeyPointer) }
    }
    if ([string]::IsNullOrWhiteSpace($env:BANK_ENCRYPTION_KEY)) { throw 'The original bank encryption key is required. Nothing was started.' }
    Write-Host "Local auth preview: loopback port $Port; database=zaylope; migrations disabled; mock OTPs visible only in this local console."
    & (Join-Path $PSScriptRoot 'start-backend.cmd')
    if ($LASTEXITCODE -ne 0) { throw "Backend stopped with exit code $LASTEXITCODE" }
} finally {
    foreach ($name in $savedLocalAuthEnvironment.Keys) { [Environment]::SetEnvironmentVariable($name, $savedLocalAuthEnvironment[$name], 'Process') }
}
