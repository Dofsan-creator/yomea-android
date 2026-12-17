# Run once on the owner's Windows computer. Never send the private files to chat.
[CmdletBinding()]
param(
    [string]$ParsersRepo = 'D:\YomeaBuild\GitHub\yomea-parsers',
    [string]$KeyDirectory = 'D:\YomeaBuild\Yomea-Keys'
)
$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME) { throw 'JAVA_HOME is not configured.' }
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
if (-not (Test-Path $keytool)) { throw 'keytool not found.' }
$gradle = Join-Path $ParsersRepo 'gradlew.bat'
if (-not (Test-Path $gradle)) { throw 'Parser repository not found.' }
$KeyDirectory = [IO.Path]::GetFullPath($KeyDirectory)
$parent = $KeyDirectory
while ($parent) {
    if (Test-Path (Join-Path $parent '.git')) { throw 'Key directory must be outside any Git repository.' }
    $next = Split-Path -Parent $parent
    if (-not $next -or $next -eq $parent) { break }
    $parent = $next
}
New-Item -ItemType Directory -Path $KeyDirectory -Force | Out-Null
$ks = Join-Path $KeyDirectory 'yomea-release.p12'
$cert = Join-Path $KeyDirectory 'yomea-certificate.der'
$parserKey = Join-Path $KeyDirectory 'parsers-signing-key.pem'
$parserPublic = Join-Path $KeyDirectory 'parsers-public-key.txt'
$certFingerprint = Join-Path $KeyDirectory 'apk-certificate-sha256.txt'
if (-not (Test-Path $ks)) {
    Write-Host 'Create a strong keystore password when keytool prompts. Do not send it to chat.'
    & $keytool -genkeypair -keystore $ks -storetype PKCS12 -alias yomea -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Yomea, O=Dofsan Studio, C=CI'
    if ($LASTEXITCODE -ne 0) { throw 'Keytool failed. Existing keys were not replaced.' }
}
& $keytool -exportcert -alias yomea -keystore $ks -storetype PKCS12 -file $cert
if ($LASTEXITCODE -ne 0) { throw 'Could not export public certificate.' }
(Get-FileHash -Algorithm SHA256 $cert).Hash.ToLowerInvariant() | Set-Content -Encoding ascii $certFingerprint
if (-not (Test-Path $parserKey)) {
    Push-Location $ParsersRepo
    try {
        $lines = & $gradle generateParsersSigningKey "-PkeyFile=$parserKey" --no-daemon --console=plain
        $exit = $LASTEXITCODE
        $lines | Out-Host
        if ($exit -ne 0) { throw 'Parser key generation failed.' }
        $pub = @($lines | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '^MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcD[A-Za-z0-9+/=]+$' })
        if ($pub.Count -ne 1) { throw 'Could not locate the public key. Retain the private key and recover the public key from the task output; do not regenerate.' }
        $pub[0] | Set-Content -Encoding ascii $parserPublic
    } finally { Pop-Location }
}
if (-not (Test-Path $parserPublic)) { throw 'Parser key exists without its public-key file. Recover the original public key; do not overwrite the private key.' }
Write-Host "Public parser key: $parserPublic"
Write-Host "Public APK certificate SHA256: $certFingerprint"
Write-Host 'Keep the .p12, PEM and password private and backed up offline. No publication performed.'
