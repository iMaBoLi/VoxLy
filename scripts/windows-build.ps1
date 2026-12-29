# Builds the VoxLy APK on Windows 10/11 (x64). Installs everything it needs and updates the source from GitHub.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'   # makes Invoke-WebRequest much faster on PowerShell 5.1
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Step($m) { Write-Host "> $m" -ForegroundColor Cyan }
# Native programs do not throw by themselves, so check the exit code.
function Run($exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "$exe failed with exit code $LASTEXITCODE" }
}
# Downloads can drop on a weak or filtered network; rustup resumes the partial file on the next try.
function Retry($exe) {
    for ($i = 1; ; $i++) {
        try { Run $exe @args; return }
        catch {
            if ($i -ge 10) { throw }
            Write-Host "Download failed, trying again ($i/10)..." -ForegroundColor Yellow
            Start-Sleep -Seconds 5
        }
    }
}
function Update-Path {
    $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
        [Environment]::GetEnvironmentVariable('Path', 'User') + ";$env:USERPROFILE\.cargo\bin"
}
function Install-Package($id, $extra) {
    $a = @('install', '--id', $id, '-e', '--accept-source-agreements', '--accept-package-agreements')
    if ($extra) { $a += $extra }
    Run winget @a
    Update-Path
}

if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
    throw 'winget is missing. Install "App Installer" from the Microsoft Store, then run this again.'
}
Update-Path

Step '1/5 Installing tools (Windows may ask for permission)'
if (-not (Get-Command git -ErrorAction SilentlyContinue)) { Install-Package 'Git.Git' }

$jdk = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium\jdk-17*" -ErrorAction SilentlyContinue | Select-Object -Last 1
if (-not $jdk) {
    Install-Package 'EclipseAdoptium.Temurin.17.JDK'
    $jdk = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium\jdk-17*" | Select-Object -Last 1
}
$env:JAVA_HOME = $jdk.FullName

# Rust on Windows links its build scripts with the Microsoft C++ tools.
$vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
$vc = if (Test-Path $vswhere) { & $vswhere -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath }
if (-not $vc) {
    Install-Package 'Microsoft.VisualStudio.2022.BuildTools' @('--override', '--quiet --wait --norestart --add Microsoft.VisualStudio.Workload.VCTools --includeRecommended')
}
# winget's Rustup package can fail with exit code 1 and hide the reason, so run the official installer.
if (-not (Get-Command rustup -ErrorAction SilentlyContinue)) {
    $init = "$env:TEMP\rustup-init.exe"
    Invoke-WebRequest 'https://win.rustup.rs/x86_64' -OutFile $init
    $env:RUSTUP_INIT_SKIP_PATH_CHECK = 'yes'   # allow an older MSI Rust to be installed too
    Retry $init -y --profile minimal --default-toolchain stable
    Update-Path
}
if (-not (rustup toolchain list | Select-String '^stable')) { Retry rustup toolchain install stable --profile minimal }
$env:RUSTUP_TOOLCHAIN = 'stable'
Retry rustup target add aarch64-linux-android
if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) { Retry cargo install cargo-ndk }

Step '2/5 Installing the Android SDK and NDK'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$env:ANDROID_HOME = $sdk
$sdkmanager = "$sdk\cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkmanager)) {
    New-Item -ItemType Directory -Force "$sdk\cmdline-tools" | Out-Null
    $zip = "$env:TEMP\android-tools.zip"
    Invoke-WebRequest 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip' -OutFile $zip
    Remove-Item -Recurse -Force "$sdk\cmdline-tools\cmdline-tools", "$sdk\cmdline-tools\latest" -ErrorAction SilentlyContinue
    Expand-Archive $zip "$sdk\cmdline-tools" -Force
    Rename-Item "$sdk\cmdline-tools\cmdline-tools" 'latest'
    Remove-Item $zip
}
$parts = 'platforms\android-35', 'build-tools\34.0.0', 'ndk\27.2.12479018'
if ($parts | Where-Object { -not (Test-Path "$sdk\$_\source.properties") }) {
    (1..50 | ForEach-Object { 'y' }) | & $sdkmanager --licenses | Out-Null
    Retry $sdkmanager 'platforms;android-35' 'build-tools;34.0.0' 'ndk;27.2.12479018'
}

Step '3/5 Updating the source from GitHub'
# Use the clone this script sits in; otherwise keep one in the user folder.
$repo = if ($PSScriptRoot -and (Test-Path "$PSScriptRoot\..\.git")) { (Resolve-Path "$PSScriptRoot\..").Path } else { "$env:USERPROFILE\VoxLy" }
if (Test-Path "$repo\.git") { Run git -C $repo pull --ff-only }
else { Run git clone --depth 1 https://github.com/iMaBoLi/VoxLy $repo }

Step '4/5 Building the APK (the first time takes a while)'
Push-Location $repo
try { Run .\gradlew.bat --build-cache assembleRelease } finally { Pop-Location }

Step '5/5 Copying the result'
$out = Join-Path ([Environment]::GetFolderPath('Desktop')) 'VoxLy.apk'
Copy-Item "$repo\app\build\outputs\apk\release\app-release.apk" $out -Force
Write-Host "APK: $out" -ForegroundColor Green
