[CmdletBinding()]
param([ValidateRange(1024,65535)][int]$Port=8080,[switch]$SyntheticAccounts)
$ErrorActionPreference='Stop'
if(-not $SyntheticAccounts){throw 'Use -SyntheticAccounts and only an existing verified synthetic account.'}
$audit=Get-Content (Join-Path $PSScriptRoot 'target/auth-runtime-audit.json') -Raw|ConvertFrom-Json
if($audit.otpDeliveryMode -ne 'LOCAL_MOCK' -or $audit.mobileDeliveryImplementation -ne 'com.zaylope.registration.verification.DevelopmentOtpDelivery' -or $audit.emailDeliveryImplementation -ne 'com.zaylope.registration.verification.DevelopmentOtpDelivery'){
    throw 'Runtime audit does not select mock delivery on both channels. Restart start-local-auth.ps1 -SyntheticAccounts first.'
}
$base="http://localhost:$Port/api/v1"
$results=@()
function Invoke-LocalOtpApi($Path,$Body,$Session){
    try{
        $response=Invoke-WebRequest -UseBasicParsing -Uri ($base+$Path) -Method Post -ContentType 'application/json' -Headers @{'Origin'='http://localhost:5173';'X-Zaylope-Request'='1'} -WebSession $Session -Body ($Body|ConvertTo-Json -Compress) -TimeoutSec 15
        return @{Status=[int]$response.StatusCode;Data=($response.Content|ConvertFrom-Json)}
    }catch{
        if($_.Exception.Response){return @{Status=[int]$_.Exception.Response.StatusCode;Data=$null}}
        throw 'Local HTTP request failed; no request data or secrets were printed.'
    }
}
foreach($channel in @('MOBILE','EMAIL')){
    $identifier=Read-Host "Existing VERIFIED synthetic $channel identifier (never a real customer contact)"
    if([string]::IsNullOrWhiteSpace($identifier)){throw 'A verified synthetic identifier is required.'}
    if(($channel -eq 'EMAIL') -ne $identifier.Contains('@')){throw 'Identifier type does not match the channel being tested.'}
    $session=New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $request=Invoke-LocalOtpApi '/auth/login/otp/request' @{identifier=$identifier} $session
    if($request.Status -ne 200 -or -not $request.Data.accepted){throw "${channel}: OTP request was not accepted (HTTP $($request.Status))."}
    Write-Host "$channel request accepted. Find its newest LOCAL DEV MOCK OTP entry in the private backend console; if none appears, stop rather than guessing."
    $secureCode=Read-Host 'Enter that console OTP privately' -AsSecureString
    $pointer=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureCode)
    try{
        $code=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
        if($code -notmatch '^\d{6}$'){throw 'Enter a six-digit code; no verification was sent.'}
        $body=@{identifier=$identifier;challengeId=$request.Data.challengeId;code=$code}
        $last=([int]::Parse($code.Substring(5,1))+1)%10
        $wrong=@{identifier=$identifier;challengeId=$request.Data.challengeId;code=($code.Substring(0,5)+[string]$last)}
        $rejected=Invoke-LocalOtpApi '/auth/login/otp/verify' $wrong $session
        if($rejected.Status -ne 400){throw "${channel}: expected invalid OTP rejection; got HTTP $($rejected.Status)."}
        $verified=Invoke-LocalOtpApi '/auth/login/otp/verify' $body $session
        if($verified.Status -ne 200 -or -not $verified.Data.authenticated -or $verified.Data.sessionScope -ne 'AUTHENTICATED'){throw "${channel}: verification did not establish authentication (HTTP $($verified.Status))."}
        if(($channel -eq 'EMAIL' -and -not $verified.Data.emailVerified) -or ($channel -eq 'MOBILE' -and -not $verified.Data.mobileVerified)){
            [void](Invoke-LocalOtpApi '/auth/logout' @{} $session)
            throw 'The entered contact is not independently verified; alternate-contact login does not count as a channel-delivery test.'
        }
        $replay=Invoke-LocalOtpApi '/auth/login/otp/verify' $body $session
        if($replay.Status -ne 400){throw "${channel}: consumed-code replay was not rejected."}
        $logout=Invoke-LocalOtpApi '/auth/logout' @{} $session
        $results+=@{channel=$channel;challengeId=$request.Data.challengeId;adapter='DevelopmentOtpDelivery';consoleCodeEnteredPrivately=$true;requestStatus=$request.Status;invalidStatus=$rejected.Status;verifyStatus=$verified.Status;authenticated=$true;replayStatus=$replay.Status;logoutStatus=$logout.Status}
        @{capturedAt=[DateTime]::UtcNow.ToString('o');database='zaylope';port=$Port;transport='real HTTP to running backend';channels=$results;secretsIncluded=$false;complete=($results.Count -eq 2)}|
            ConvertTo-Json -Depth 5|Set-Content -LiteralPath (Join-Path $PSScriptRoot 'target/mock-otp-live-verification.json')
        Write-Host "$channel verified: request=200, invalid=400, correct=200, replay=400; secrets omitted."
    }finally{
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
        $code=$null;$body=$null;$wrong=$null;$secureCode=$null;$session=$null
    }
}
$evidence=@{capturedAt=[DateTime]::UtcNow.ToString('o');database='zaylope';port=$Port;transport='real HTTP to running backend';channels=$results;secretsIncluded=$false;complete=$true}
$path=Join-Path $PSScriptRoot 'target/mock-otp-live-verification.json'
$evidence|ConvertTo-Json -Depth 5|Set-Content -LiteralPath $path
Write-Host 'Both channels passed. Redacted evidence saved to target/mock-otp-live-verification.json.'
