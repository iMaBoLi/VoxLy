<# :
@echo off
rem VoxLy builder: makes the Android APK and the Windows app and puts both on the Desktop.
set "VOXLY=%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "iex (Get-Content -Raw -Encoding UTF8 -LiteralPath '%~f0')"
pause
exit /b
#>

# Downloads come from Adoptium, Google, gradle.org, rust-lang.org, crates.io and Maven Central.
# Nothing is downloaded from Microsoft: Rust links with its own GNU tools.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$repo = $env:VOXLY.TrimEnd('\')
$root = Join-Path $env:LOCALAPPDATA 'VoxLy'
$downloads = Join-Path $root 'downloads'

function Step($text) { Write-Host "`n== $text ==" -ForegroundColor Cyan }
# Native programs do not throw by themselves, so check the exit code.
function Run($exe) {
    $ErrorActionPreference = 'Continue'   # tools write progress to stderr; only the exit code matters
    Write-Host "> $exe $args"
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "$exe failed with exit code $LASTEXITCODE" }
}
function Retry($exe) {
    for ($i = 1; ; $i++) {
        try { Run $exe @args; return }
        catch {
            if ($i -ge 10) { throw }
            Write-Host "Failed, trying again ($i/10)..."
            Start-Sleep -Seconds 5
        }
    }
}
# Resumes a partial download and checks the official checksum.
function Get-File($url, $algorithm, $hash) {
    $file = Join-Path $downloads ([Uri]::UnescapeDataString((Split-Path $url -Leaf)))
    if ((Test-Path $file) -and (Get-FileHash $file -Algorithm $algorithm).Hash -eq $hash) { return $file }
    Retry curl.exe -L --fail --connect-timeout 30 --speed-limit 1000 --speed-time 60 -C - -o $file $url
    if ((Get-FileHash $file -Algorithm $algorithm).Hash -ne $hash) {
        Remove-Item $file
        throw "$file is damaged. Run build.cmd again."
    }
    $file
}
# Each zip has one top folder, which becomes $dest.
function Expand-To($zip, $dest) {
    $tmp = "$dest.tmp"
    Remove-Item -Recurse -Force $tmp, $dest -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force $tmp | Out-Null
    Run tar.exe -xf $zip -C $tmp
    Move-Item (Get-ChildItem $tmp | Select-Object -First 1).FullName $dest
    Remove-Item -Recurse -Force $tmp, $zip
}
function Update-Path {
    $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
        [Environment]::GetEnvironmentVariable('Path', 'User') + ";$env:USERPROFILE\.cargo\bin"
}

try {
    Step '1/5 Java and Gradle'
    Update-Path
    New-Item -ItemType Directory -Force $downloads | Out-Null

    $jdk = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium\jdk-17*" -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path "$($_.FullName)\bin\jpackage.exe" } | Select-Object -First 1
    if (Test-Path "$root\jdk-17\bin\jpackage.exe") { $env:JAVA_HOME = "$root\jdk-17" }
    elseif ($jdk) { $env:JAVA_HOME = $jdk.FullName }
    else {
        $release = Invoke-RestMethod 'https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse'
        $package = @($release)[0].binary.package
        Expand-To (Get-File $package.link SHA256 $package.checksum) "$root\jdk-17"
        $env:JAVA_HOME = "$root\jdk-17"
    }
    Write-Host "JDK: $env:JAVA_HOME"

    # The same Gradle as gradle\wrapper\gradle-wrapper.properties.
    $wrapper = Get-Content "$repo\gradle\wrapper\gradle-wrapper.properties" -Raw
    $url = [regex]::Match($wrapper, '(?m)^distributionUrl=(\S+)').Groups[1].Value -replace '\\:', ':'
    $version = [regex]::Match($url, 'gradle-([\d.]+)-').Groups[1].Value
    # A Gradle that is already here is used: an unzipped folder next to build.cmd, the one an
    # earlier build left, or the one gradlew downloaded.
    $gradle = @(
        "$repo\gradle-$version\bin\gradle.bat",
        "$root\gradle-$version\bin\gradle.bat",
        "$env:USERPROFILE\.gradle\wrapper\dists\gradle-$version-*\*\gradle-$version\bin\gradle.bat"
    ) | ForEach-Object { Get-Item $_ -ErrorAction SilentlyContinue } | Select-Object -First 1 -ExpandProperty FullName
    if (-not $gradle) {
        # A zip next to build.cmd is copied, not moved; a half-downloaded one is resumed.
        $zip = Get-ChildItem "$repo\*" -Include "gradle-$version-bin*.zip", "gradle-$version-all*.zip" -File |
            Select-Object -First 1
        if ($zip) {
            if ($zip.Name -like '*-all*') { $url = $url -replace '-bin\.zip$', '-all.zip' }
            Write-Host "Using $($zip.Name)"
            Copy-Item $zip.FullName (Join-Path $downloads (Split-Path $url -Leaf)) -Force
        }
        Retry curl.exe -sS -L --fail --connect-timeout 30 -o "$downloads\gradle.sha256" "$url.sha256"
        Expand-To (Get-File $url SHA256 (Get-Content "$downloads\gradle.sha256" -Raw).Trim()) "$root\gradle-$version"
        $gradle = "$root\gradle-$version\bin\gradle.bat"
    }
    Write-Host "Gradle: $gradle"

    Step '2/5 Android SDK'
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
    $env:ANDROID_HOME = $sdk
    # Folder, file, Google's SHA-1.
    $packages = @(
        @('platforms\android-35', 'platform-35_r02.zip', '0bb560a90a7a2cbd0dd8348224d518b638fe7949'),
        @('build-tools\34.0.0', 'build-tools_r34-windows.zip', '62cfde1b6fcc3ad12a4d2ba1b537e752768bfd47'),
        @('ndk\27.2.12479018', 'android-ndk-r27c-windows.zip', 'ac5f7762764b1f15341094e148ad4f847d050c38')
    )
    foreach ($p in $packages) {
        $dir, $file, $sha1 = $p
        if (Test-Path "$sdk\$dir\source.properties") { Write-Host "${dir}: installed"; continue }
        New-Item -ItemType Directory -Force (Split-Path "$sdk\$dir") | Out-Null
        Expand-To (Get-File "https://dl.google.com/android/repository/$file" SHA1 $sha1) "$sdk\$dir"
    }
    # Accepts the Android SDK license, as the build requires.
    New-Item -ItemType Directory -Force "$sdk\licenses" | Out-Null
    if (-not (Test-Path "$sdk\licenses\android-sdk-license")) {
        Set-Content "$sdk\licenses\android-sdk-license" "`n24333f8a63b6825ea9c5514f83c2829b004d1fee" -Encoding ascii
    }

    Step '3/5 Rust'
    $env:CARGO_NET_RETRY = '10'
    if (-not (Get-Command rustup -ErrorAction SilentlyContinue)) {
        $url = 'https://static.rust-lang.org/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe'
        Retry curl.exe -sS -L --fail --connect-timeout 30 -o "$downloads\rustup-init.sha256" "$url.sha256"
        $sum = ((Get-Content "$downloads\rustup-init.sha256" -Raw).Trim() -split '\s+')[0]
        $env:RUSTUP_INIT_SKIP_PATH_CHECK = 'yes'
        Retry (Get-File $url SHA256 $sum) -y --profile minimal --default-toolchain none
        Update-Path
    }
    $env:RUSTUP_TOOLCHAIN = 'stable-x86_64-pc-windows-gnu'
    Retry rustup toolchain install $env:RUSTUP_TOOLCHAIN --profile minimal --force-non-host
    Retry rustup target add aarch64-linux-android
    $env:Path += ";$(rustc --print sysroot)\lib\rustlib\x86_64-pc-windows-gnu\bin\self-contained"

    Step '4/5 Android APK (the first time takes a while)'
    $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER =
        "$sdk\ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android26-clang.cmd"
    $version = [regex]::Match((Get-Content "$repo\app\build.gradle.kts" -Raw), 'versionName = "([^"]+)"').Groups[1].Value
    $desktop = [Environment]::GetFolderPath('Desktop')
    $options = '--no-daemon', '--console=plain', '--build-cache',
        '-Dorg.gradle.internal.repository.max.tentatives=6',
        '-Dorg.gradle.internal.http.connectionTimeout=60000',
        '-Dorg.gradle.internal.http.socketTimeout=60000'
    Push-Location "$repo\native"
    try { Retry cargo build --release --target aarch64-linux-android } finally { Pop-Location }
    New-Item -ItemType Directory -Force "$repo\app\src\main\jniLibs\arm64-v8a" | Out-Null
    Copy-Item "$repo\native\target\aarch64-linux-android\release\libvoxly_asr.so" "$repo\app\src\main\jniLibs\arm64-v8a" -Force
    Run $gradle -p $repo @options assembleRelease -PprebuiltNative
    $apk = "$desktop\VoxLy-$version.apk"
    Copy-Item "$repo\app\build\outputs\apk\release\app-release.apk" $apk -Force

    Step '5/5 Windows app'
    Remove-Item Env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER
    Push-Location "$repo\desktop"
    try { Retry cargo build --release } finally { Pop-Location }
    $exe = "$desktop\VoxLy-$version-windows-x64.exe"
    Copy-Item "$repo\desktop\target\release\voxly.exe" $exe -Force

    Write-Host "`nDone:`n  $apk`n  $exe" -ForegroundColor Green
}
catch {
    Write-Host "`nERROR: $_" -ForegroundColor Red
}
