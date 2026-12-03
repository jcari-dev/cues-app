# Asks for your site, creates .env with fresh secrets and starts Cues. Never overwrites an existing .env.
# Run with: powershell -ExecutionPolicy Bypass -File setup.ps1
param([string]$Site)
$ErrorActionPreference = 'Stop'
$env_file = Join-Path $PSScriptRoot '.env'
if (Test-Path $env_file) {
    Write-Host '.env already exists, so it was not changed.'
} else {
    if (-not $Site) { $Site = Read-Host 'Your site, for example https://app.example.com [http://localhost:3000]' }
    if (-not $Site) { $Site = 'http://localhost:3000' }
    $Site = $Site.Trim().TrimEnd('/')
    if ($Site -notmatch '^https?://[A-Za-z0-9.-]+(:[0-9]+)?$') {
        Write-Host 'That is not a site address. Use one like https://app.example.com, without a path.'
        exit 1
    }
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    function New-Secret([int]$bytes) {
        $buffer = New-Object byte[] $bytes
        $random.GetBytes($buffer)
        -join ($buffer | ForEach-Object { $_.ToString('x2') })
    }
    $text = [IO.File]::ReadAllText((Join-Path $PSScriptRoot '.env.example'))
    foreach ($pair in @(@('CUES_DB_PASSWORD', 24), @('CUES_SIGNING_SECRET', 32), @('CUES_SERVER_KEY', 24), @('CUES_ADMIN_PASSWORD', 12))) {
        $text = $text -replace "(?m)^$($pair[0])=(?=\r?$)", "$($pair[0])=$(New-Secret $pair[1])"
    }
    $text = $text -replace '(?m)^CUES_ALLOWED_ORIGINS=(?=\r?$)', "CUES_ALLOWED_ORIGINS=$Site"
    [IO.File]::WriteAllText($env_file, $text, (New-Object Text.UTF8Encoding $false))
    Write-Host "Created .env with fresh secrets for $Site."
    Write-Host 'If you ever recreate it, run docker compose down -v first. That deletes stored data, but the database keeps its first password.'
}
Set-Location $PSScriptRoot
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host 'In about 20 seconds, open http://localhost:8080/support/setup.html to connect your site.'
Write-Host 'Sign in as admin with CUES_ADMIN_PASSWORD from .env.'
