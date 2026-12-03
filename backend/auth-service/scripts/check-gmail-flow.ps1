param([switch]$SkipVerification)

$ErrorActionPreference = 'Stop'
$taskProject = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$taskConfigPath = Join-Path $taskProject '.env'

function Read-PrivateLinkToken([string]$Prompt, [string]$ExpectedPath) {
    $secure = Read-Host -Prompt $Prompt -AsSecureString
    $link = [System.Net.NetworkCredential]::new('', $secure).Password
    try {
        $uri = [uri]$link
        if ($uri.Host -ne 'localhost' -or $uri.AbsolutePath -ne $ExpectedPath) { throw 'Unexpected link.' }
        $match = [regex]::Match($uri.Query, '(?:\?|&)token=([A-Za-z0-9_-]+)(?:&|$)')
        if (-not $match.Success) { throw 'Missing token.' }
        return $match.Groups[1].Value
    } finally { $link = $null; $secure = $null }
}

try {
    $line = Get-Content -LiteralPath $taskConfigPath | Where-Object { $_ -like 'AUTH_GMAIL_ADDRESS=*' } | Select-Object -First 1
    if (-not $line) { throw 'Missing local Gmail address.' }
    $email = $line.Substring('AUTH_GMAIL_ADDRESS='.Length).Trim()
    if (-not $email -or $email.StartsWith('replace-')) { throw 'Configure the Gmail address in .env.' }
    $portLine = Get-Content -LiteralPath $taskConfigPath | Where-Object { $_ -like 'GATEWAY_HOST_PORT=*' } | Select-Object -First 1
    $gatewayPort = if ($portLine) { $portLine.Substring('GATEWAY_HOST_PORT='.Length).Trim() } else { '18080' }
    if ($gatewayPort -notmatch '^\d{1,5}$' -or [int]$gatewayPort -lt 1 -or [int]$gatewayPort -gt 65535) { throw 'Invalid Gateway port in .env.' }
    $taskApi = "http://localhost:$gatewayPort/api/v1/auth"

    if (-not $SkipVerification) {
        Write-Host 'Copy the verification link from your email. Paste it below; input will not be displayed.'
        $token = Read-PrivateLinkToken 'Verification link' '/auth/verify-email'
        Invoke-RestMethod -Method Post -Uri "$taskApi/verify-email" -ContentType 'application/json' -Body (@{ token = $token } | ConvertTo-Json -Compress) | Out-Null
        $token = $null
        Write-Host 'Email verification passed.'
    }

    Invoke-RestMethod -Method Post -Uri "$taskApi/magic-link" -ContentType 'application/json' -Body (@{ email = $email } | ConvertTo-Json -Compress) | Out-Null
    Write-Host 'A sign-in email was requested. Copy its link and paste it below; input will not be displayed.'
    $token = Read-PrivateLinkToken 'Sign-in link' '/auth/magic-link'
    $login = Invoke-RestMethod -Method Post -Uri "$taskApi/magic-link/consume" -ContentType 'application/json' -Body (@{ token = $token } | ConvertTo-Json -Compress)
    $token = $null
    if (-not $login.accessToken) { throw 'The account requires an MFA challenge; use a fresh test account without MFA for this check.' }
    $headers = @{ Authorization = 'Bearer ' + $login.accessToken }
    $account = Invoke-RestMethod -Uri "$taskApi/me" -Headers $headers
    if (-not $account.emailVerified -or $account.email -ne $email.ToLowerInvariant()) { throw 'Unexpected account response.' }
    Write-Host 'Magic-link sign-in and current-user lookup passed.'
    Invoke-RestMethod -Method Post -Uri "$taskApi/logout" -Headers $headers | Out-Null
    $revoked = $false
    try { Invoke-RestMethod -Uri "$taskApi/me" -Headers $headers | Out-Null }
    catch { if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 401) { $revoked = $true } else { throw } }
    if (-not $revoked) { throw 'The logged-out session was still accepted.' }
    $headers = $null; $login = $null
    Write-Host 'Logout and session revocation passed.'
    Write-Host 'GMAIL AUTH CHECK PASSED'
} catch {
    Write-Host 'The check could not complete. No email links or tokens were printed.'
    if ($_.Exception.Response) { Write-Host ('HTTP status: ' + [int]$_.Exception.Response.StatusCode) }
    Write-Host 'If verification already succeeded, rerun with -SkipVerification.'
    exit 1
}
