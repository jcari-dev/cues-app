# Sets up and starts Cues. Run it again to start Cues and see the link and password.
# Run with: powershell -ExecutionPolicy Bypass -File setup.ps1
# To skip the questions, add: https://yoursite.com cues.yoursite.com
param([string]$Site, [string]$Domain)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env_file = Join-Path $PSScriptRoot '.env'

function Stop-Setup([string]$message) { Write-Host $message; exit 1 }
function Get-Value([string]$name) {
    foreach ($line in [IO.File]::ReadAllLines($env_file)) { if ($line.StartsWith("$name=")) { return $line.Substring($name.Length + 1) } }
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Stop-Setup 'Install Docker first: https://docs.docker.com/get-docker/' }
cmd /c 'docker info >nul 2>&1'
if ($LASTEXITCODE -ne 0) { Stop-Setup 'Start Docker, then run this again.' }

if (-not (Test-Path $env_file)) {
    if (-not $Site) {
        $Site = Read-Host 'Your website (Enter to just try it here)'
        if ($Site -and $Site -notmatch '^(http://)?localhost') { $Domain = Read-Host 'Address for Cues, like cues.yoursite.com' }
    }
    if (-not $Site) { $Site = 'http://localhost:3000' }
    elseif ($Site -match '^localhost') { $Site = "http://$Site" }
    elseif ($Site -notmatch '^https?://') { $Site = "https://$Site" }
    # Keep only the part a browser sends as the origin.
    $Site = $Site.Trim() -replace '^(https?://[^/]*).*$', '$1'
    $Domain = "$Domain".Trim() -replace '^https?://', '' -replace '/.*$', ''
    if ($Site -notmatch '^https?://[A-Za-z0-9.-]+(:[0-9]+)?$') { Stop-Setup "Not a website address: $Site" }
    if ($Domain -notmatch '^[A-Za-z0-9.-]*$') { Stop-Setup "Not an address for Cues: $Domain" }
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    function New-Secret([int]$bytes) {
        $buffer = New-Object byte[] $bytes
        $random.GetBytes($buffer)
        -join ($buffer | ForEach-Object { $_.ToString('x2') })
    }
    $values = [ordered]@{
        CUES_DB_PASSWORD = New-Secret 24; CUES_SIGNING_SECRET = New-Secret 32; CUES_SERVER_KEY = New-Secret 24
        CUES_ADMIN_PASSWORD = New-Secret 12; CUES_ALLOWED_ORIGINS = $Site; CUES_DOMAIN = $Domain
        COMPOSE_PROFILES = $(if ($Domain) { 'https' } else { '' })
    }
    $text = [IO.File]::ReadAllText((Join-Path $PSScriptRoot '.env.example'))
    foreach ($name in $values.Keys) { $text = $text -replace "(?m)^$name=(?=\r?$)", "$name=$($values[$name])" }
    [IO.File]::WriteAllText($env_file, $text, (New-Object Text.UTF8Encoding $false))
}

Write-Host 'Starting, a minute or two the first time... ' -NoNewline
cmd /c 'docker compose up -d --build --wait > setup.log 2>&1'
if ($LASTEXITCODE -ne 0) {
    Write-Host 'it did not start:'
    Get-Content setup.log -Tail 5 | Write-Host
    exit 1
}
Write-Host 'ready.'

$Domain = Get-Value 'CUES_DOMAIN'
$url = if ($Domain) { "https://$Domain" } else { 'http://localhost:8080' }
if ($Domain) {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    for ($try = 1; ; $try++) {
        try { Invoke-WebRequest "$url/healthz" -UseBasicParsing -TimeoutSec 5 | Out-Null; break } catch {
            if ($try -ge 10) { Stop-Setup "$Domain does not reach this server yet. Point it here, open ports 80 and 443, then run this again." }
            Start-Sleep 3
        }
    }
}
Write-Host "`n$url/support/setup.html`nName: $(Get-Value 'CUES_ADMIN_USER')`nPassword: $(Get-Value 'CUES_ADMIN_PASSWORD')"
