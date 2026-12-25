# Create an update key only on this computer. Never ship it in the APK or Git.
$ErrorActionPreference = 'Stop'
$directory = Join-Path $HOME '.android\fader-tv'
$store = Join-Path $directory 'release.p12'
$passwordPath = Join-Path $directory 'password.txt'
if ((Test-Path -LiteralPath $store) -or (Test-Path -LiteralPath $passwordPath)) {
    throw "Signing material already exists in $directory; nothing was changed."
}
New-Item -Path $directory -ItemType Directory -Force | Out-Null
$random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 32
$random.GetBytes($bytes)
$random.Dispose()
$env:FADER_SIGNING_PASS = [Convert]::ToBase64String($bytes)
try {
    & keytool.exe -genkeypair -noprompt -storetype PKCS12 -keystore $store -alias fader-tv -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Fader TV Personal' -storepass:env FADER_SIGNING_PASS
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
    [System.IO.File]::WriteAllText($passwordPath, $env:FADER_SIGNING_PASS)
} finally {
    Remove-Item -LiteralPath Env:FADER_SIGNING_PASS
}
Write-Output "Keep a private backup of $directory for future updates."
