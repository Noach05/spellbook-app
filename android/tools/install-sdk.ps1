# Installs the Android SDK command-line tools, platform 35 and build-tools into %LOCALAPPDATA%\Android\Sdk
# (the folder Android Studio uses too). Windows PowerShell. You accept Google's SDK licences yourself when asked.
# -AcceptLicenses answers y to every licence prompt (only use it if you have read and accept them).
param([switch]$AcceptLicenses)
$ErrorActionPreference = 'Stop'
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$tools = Join-Path $sdk 'cmdline-tools\latest'
if (-not (Test-Path (Join-Path $tools 'bin\sdkmanager.bat'))) {
    New-Item -ItemType Directory -Force (Join-Path $sdk 'cmdline-tools') | Out-Null
    $zip = Join-Path $env:TEMP 'android-cmdline-tools.zip'
    Write-Host 'Downloading command-line tools (~150 MB)...'
    curl.exe -fL -o $zip 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip'
    $tmp = Join-Path $env:TEMP 'android-cmdline-tools'
    if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
    Expand-Archive $zip $tmp
    Move-Item (Join-Path $tmp 'cmdline-tools') $tools
    Remove-Item $zip
}
$sm = Join-Path $tools 'bin\sdkmanager.bat'
if ($AcceptLicenses) {
    (@('y') * 30) -join "`n" | & $sm "--sdk_root=$sdk" --licenses
} else {
    Write-Host 'Read the licences below and answer y to accept them.'
    & $sm "--sdk_root=$sdk" --licenses
}
& $sm "--sdk_root=$sdk" 'platform-tools' 'platforms;android-35' 'build-tools;35.0.0'
[Environment]::SetEnvironmentVariable('ANDROID_HOME', $sdk, 'User')
Set-Content -Path (Join-Path $PSScriptRoot '..\local.properties') -Value ('sdk.dir=' + ($sdk -replace '\\', '/')) -Encoding ascii
Write-Host "Done. SDK in $sdk, ANDROID_HOME set for new terminals, android/local.properties written."
