# Creates .env from .env.example with fresh secrets, so the first `docker compose up` works.
# Never overwrites an existing .env. Run with: powershell -ExecutionPolicy Bypass -File setup.ps1
$ErrorActionPreference = 'Stop'
$env_file = Join-Path $PSScriptRoot '.env'
if (Test-Path $env_file) {
    Write-Host '.env already exists, so nothing was changed.'
    exit 0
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
[IO.File]::WriteAllText($env_file, $text, (New-Object Text.UTF8Encoding $false))
Write-Host 'Created .env with fresh secrets. The support sign-in is admin with CUES_ADMIN_PASSWORD from .env.'
Write-Host 'Next: put your site in CUES_ALLOWED_ORIGINS in .env, then run: docker compose up -d --build'
Write-Host 'If you ever recreate .env, run docker compose down -v first. That deletes stored data, but the database keeps its first password.'
