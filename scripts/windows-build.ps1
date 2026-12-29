# VoxLy APK builder for Windows 10/11 (x64). Open build-windows.cmd in the project folder.
# Installs what is missing and builds the project as it is on disk (update it yourself).
param([switch]$Worker, [string]$Mirror = 'tuna')
$ErrorActionPreference = 'Stop'

# Where things are downloaded from. The mirrors help when Rust's or Google's servers do not connect.
# Picking a mirror also takes the Android SDK, Gradle and the libraries from Tencent and Aliyun.
$servers = [ordered]@{
    tuna     = @('TUNA mirror (China)', 'https://mirrors.tuna.tsinghua.edu.cn/rustup', '/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe', 'sparse+https://mirrors.tuna.tsinghua.edu.cn/crates.io-index/')
    rsproxy  = @('RsProxy mirror (China)', 'https://rsproxy.cn', '/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe', 'sparse+https://rsproxy.cn/index/')
    official = @('Official (rust-lang.org)', 'https://static.rust-lang.org', '/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe')
}

# --- Build: runs in a hidden second PowerShell so the window stays responsive ---
if ($Worker) {
    $ProgressPreference = 'SilentlyContinue'
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $env:RUSTUP_DIST_SERVER = $servers[$Mirror][1]
    $initPath = $servers[$Mirror][2]

    function Step($m) { Write-Host "> $m" -ForegroundColor Cyan }
    # Native programs do not throw by themselves, so check the exit code.
    function Run($exe) {
        $ErrorActionPreference = 'Continue'   # tools write progress to stderr; only the exit code matters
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
    # Resumes a partial download and accepts the file only if its checksum is the official one.
    function Get-File($url, $file, $algorithm, $hash) {
        if ((Test-Path $file) -and (Get-FileHash $file -Algorithm $algorithm).Hash -eq $hash) { return }
        Write-Host "Downloading $url (large files take a while)"
        Retry curl.exe -sS -L --fail --connect-timeout 30 -C - -o $file $url
        if ((Get-FileHash $file -Algorithm $algorithm).Hash -ne $hash) {
            Remove-Item $file
            throw "The downloaded file is damaged: $url. Run the build again."
        }
    }
    # Downloads a zip with one top folder and puts that folder at $dest.
    function Install-Zip($url, $algorithm, $hash, $dest) {
        $zip = Join-Path $env:TEMP (Split-Path $url -Leaf)
        Get-File $url $zip $algorithm $hash
        $tmp = "$dest.tmp"
        Remove-Item -Recurse -Force $tmp, $dest -ErrorAction SilentlyContinue
        New-Item -ItemType Directory -Force $tmp | Out-Null
        Run tar.exe -xf $zip -C $tmp   # much faster than Expand-Archive
        Move-Item (Get-ChildItem $tmp | Select-Object -First 1).FullName $dest
        Remove-Item -Recurse -Force $tmp, $zip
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

    $env:CARGO_NET_RETRY = '10'

    try {
        # Rust libraries (crates) come from the same mirror. Cargo reads this file when it builds native\.
        $cargoConfig = Join-Path (Split-Path $PSScriptRoot -Parent) 'native\.cargo\config.toml'
        $cargoArgs = @()
        if ($Mirror -ne 'official') {
            New-Item -ItemType Directory -Force (Split-Path $cargoConfig) | Out-Null
            Set-Content $cargoConfig -Encoding ascii -Value @"
[source.crates-io]
replace-with = "voxly"
[source.voxly]
registry = "$($servers[$Mirror][3])"
"@
            $cargoArgs = @('--config', $cargoConfig)
        }
        else { Remove-Item $cargoConfig -ErrorAction SilentlyContinue }

        if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
            throw 'winget is missing. Install "App Installer" from the Microsoft Store, then run this again.'
        }
        Update-Path

        Step '1/4 Installing tools (Windows may ask for permission)'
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
            Invoke-WebRequest "$($env:RUSTUP_DIST_SERVER)$initPath" -OutFile $init
            $env:RUSTUP_INIT_SKIP_PATH_CHECK = 'yes'   # allow an older MSI Rust to be installed too
            Retry $init -y --profile minimal --default-toolchain stable
            Update-Path
        }
        $installed = & { $ErrorActionPreference = 'Continue'; rustup toolchain list 2>$null }
        if (-not ($installed -match '^stable')) { Retry rustup toolchain install stable --profile minimal }
        $env:RUSTUP_TOOLCHAIN = 'stable'
        Retry rustup target add aarch64-linux-android
        if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) { Retry cargo @cargoArgs install cargo-ndk }

        Step '2/4 Installing the Android SDK and NDK'
        $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
        $env:ANDROID_HOME = $sdk
        # Fetched directly (sdkmanager cannot use a mirror); the checksums are Google's.
        $androidRepo = if ($Mirror -eq 'official') { 'https://dl.google.com/android/repository' }
            else { 'https://mirrors.cloud.tencent.com/AndroidSDK' }
        $packages = @(
            @('platforms\android-35', 'platform-35_r02.zip', '0bb560a90a7a2cbd0dd8348224d518b638fe7949'),
            @('build-tools\34.0.0', 'build-tools_r34-windows.zip', '62cfde1b6fcc3ad12a4d2ba1b537e752768bfd47'),
            @('ndk\27.2.12479018', 'android-ndk-r27c-windows.zip', 'ac5f7762764b1f15341094e148ad4f847d050c38')
        )
        foreach ($p in $packages) {
            $dir, $file, $sha1 = $p
            if (Test-Path "$sdk\$dir\source.properties") { continue }
            New-Item -ItemType Directory -Force (Split-Path "$sdk\$dir") | Out-Null
            Install-Zip "$androidRepo/$file" SHA1 $sha1 "$sdk\$dir"
        }
        # Accepts the Android SDK license, as the build requires.
        New-Item -ItemType Directory -Force "$sdk\licenses" | Out-Null
        if (-not (Test-Path "$sdk\licenses\android-sdk-license")) {
            Set-Content "$sdk\licenses\android-sdk-license" "`n24333f8a63b6825ea9c5514f83c2829b004d1fee" -Encoding ascii
        }

        Step '3/4 Building the APK (the first time takes a while)'
        $repo = Split-Path $PSScriptRoot -Parent
        Push-Location $repo
        try {
            $gradle = '.\gradlew.bat'
            # No daemon: a daemon outlives Stop and keeps Cargo locked for the next build.
            $gradleArgs = @('--no-daemon', '--build-cache', 'assembleRelease')
            if ($Mirror -ne 'official') {
                # Same version as gradle/wrapper/gradle-wrapper.properties.
                $home8 = "$env:LOCALAPPDATA\VoxLy\gradle-8.10.2"
                if (-not (Test-Path "$home8\bin\gradle.bat")) {
                    New-Item -ItemType Directory -Force (Split-Path $home8) | Out-Null
                    Install-Zip 'https://mirrors.cloud.tencent.com/gradle/gradle-8.10.2-bin.zip' SHA256 '31c55713e40233a8303827ceb42ca48a47267a0ad4bab9177123121e71524c26' $home8
                }
                $gradle = "$home8\bin\gradle.bat"
                $init = "$env:TEMP\voxly-mirrors.gradle"
                Set-Content $init -Encoding ascii -Value @'
def mirrors = { repos ->
    repos.clear()
    ['google', 'public', 'gradle-plugin'].each { name -> repos.maven { url = "https://maven.aliyun.com/repository/$name" } }
}
settingsEvaluated { s ->
    mirrors(s.pluginManagement.repositories)
    mirrors(s.dependencyResolutionManagement.repositories)
}
'@
                # A slow mirror: Gradle gives up on a repository after 3 timeouts, so wait longer and try more.
                $gradleArgs = @('-I', $init,
                    '-Dorg.gradle.internal.repository.max.tentatives=6',
                    '-Dorg.gradle.internal.repository.initial.backoff=500',
                    '-Dorg.gradle.internal.http.connectionTimeout=60000',
                    '-Dorg.gradle.internal.http.socketTimeout=60000') + $gradleArgs
            }
            Run $gradle @gradleArgs
        } finally { Pop-Location }

        Step '4/4 Copying the result'
        $out = Join-Path ([Environment]::GetFolderPath('Desktop')) 'VoxLy.apk'
        Copy-Item "$repo\app\build\outputs\apk\release\app-release.apk" $out -Force
        Write-Host "APK: $out" -ForegroundColor Green
        exit 0
    }
    catch {
        Write-Host "ERROR: $_"
        exit 1
    }
}

# --- Window ---
try {
    Add-Type -AssemblyName System.Windows.Forms, System.Drawing
    [Windows.Forms.Application]::EnableVisualStyles()
    function Color($hex) { [Drawing.ColorTranslator]::FromHtml($hex) }
    function Font($size, $style = 'Regular', $name = 'Segoe UI') { New-Object Drawing.Font($name, $size, [Drawing.FontStyle]$style) }
    function Add-Control($type, $x, $y, $w, $h, $text) {
        $c = New-Object "Windows.Forms.$type"
        $c.SetBounds($x, $y, $w, $h)
        $c.Text = $text
        $form.Controls.Add($c)
        $c
    }
    function Add-Button($x, $w, $text, $back) {
        $b = Add-Control Button $x 494 $w 44 $text
        $b.FlatStyle = 'Flat'; $b.FlatAppearance.BorderSize = 0
        $b.BackColor = Color $back; $b.Font = Font 11 Bold; $b.Cursor = 'Hand'
        $b
    }

    # Same colors as the app.
    $form = New-Object Windows.Forms.Form
    $form.Text = 'VoxLy builder'
    $form.ClientSize = New-Object Drawing.Size(760, 558)
    $form.FormBorderStyle = 'FixedSingle'; $form.MaximizeBox = $false
    $form.StartPosition = 'CenterScreen'
    $form.BackColor = Color '#0D1230'; $form.ForeColor = Color '#EAEDF8'
    $form.Font = Font 10

    $title = Add-Control Label 20 18 460 42 'VoxLy builder'
    $title.Font = Font 20 Bold
    $sub = Add-Control Label 24 62 460 22 'Builds VoxLy.apk and saves it to your Desktop.'
    $sub.ForeColor = Color '#B0B9D6'

    # A voice waveform; it moves only while a build is running.
    $script:phase = 0
    $wave = Add-Control PictureBox 500 18 236 70 ''
    $wave.Add_Paint({
        param($s, $e)
        $rect = New-Object Drawing.Rectangle(0, 0, 236, 70)
        $brush = New-Object Drawing.Drawing2D.LinearGradientBrush($rect, (Color '#7C6CFF'), (Color '#35D0E5'), [single]0)
        for ($i = 0; $i -lt 24; $i++) {
            $h = [int](8 + 56 * [Math]::Abs([Math]::Sin($i * 0.55 + $script:phase) * [Math]::Sin(($i + 1) * [Math]::PI / 25)))
            $e.Graphics.FillRectangle($brush, $i * 10, [int](35 - $h / 2), 5, $h)
        }
        $brush.Dispose()
    })

    $names = 'Install tools', 'Android SDK and NDK', 'Build the APK', 'Copy to Desktop'
    $steps = for ($i = 0; $i -lt 4; $i++) {
        $l = Add-Control Label 24 (112 + 36 * $i) 220 28 "$($i + 1).  $($names[$i])"
        $l.ForeColor = Color '#6F7AA0'; $l.Font = Font 11; $l
    }

    $serverLabel = Add-Control Label 24 278 212 22 'Download servers'
    $serverLabel.ForeColor = Color '#B0B9D6'
    $combo = Add-Control ComboBox 24 302 212 28 ''
    $combo.DropDownStyle = 'DropDownList'
    foreach ($v in $servers.Values) { [void]$combo.Items.Add($v[0]) }
    $combo.SelectedIndex = 0

    $box = Add-Control TextBox 260 112 476 300 ''
    $box.Multiline = $true; $box.ReadOnly = $true; $box.ScrollBars = 'Vertical'; $box.MaxLength = 0
    $box.BackColor = Color '#192444'; $box.ForeColor = Color '#EAEDF8'; $box.BorderStyle = 'None'
    $box.Font = Font 9 Regular 'Consolas'

    $bar = Add-Control ProgressBar 24 430 712 8 ''
    $bar.Maximum = 4
    $status = Add-Control Label 24 450 712 36 'Ready.'
    $build = Add-Button 24 200 'Build APK' '#7C6CFF'
    $stop = Add-Button 236 110 'Stop' '#29365F'
    $open = Add-Button 358 160 'Show APK' '#29365F'
    $stop.Enabled = $false; $open.Enabled = $false
    $form.AcceptButton = $build

    function Read-Log {
        if (-not (Test-Path $script:log)) { return }
        $fs = [IO.File]::Open($script:log, 'Open', 'Read', 'ReadWrite')
        try {
            [void]$fs.Seek($script:pos, 'Begin')
            $reader = New-Object IO.StreamReader($fs)
            $new = $reader.ReadToEnd()
            $script:pos = $fs.Position
        } finally { $fs.Dispose() }
        if (-not $new) { return }
        $box.AppendText(($new -replace "`r?`n", "`r`n"))
        foreach ($m in [regex]::Matches($new, '(?m)^> ([1-4])/4 ')) {
            $n = [int]$m.Groups[1].Value
            $bar.Value = $n - 1
            for ($i = 0; $i -lt 4; $i++) {
                $steps[$i].ForeColor = Color $(if ($i -lt $n - 1) { '#35D0E5' } elseif ($i -eq $n - 1) { '#EAEDF8' } else { '#6F7AA0' })
                $steps[$i].Font = Font 11 $(if ($i -eq $n - 1) { 'Bold' } else { 'Regular' })
            }
            $status.Text = "$($names[$n - 1])..."
        }
    }
    function Stop-Build {
        if ($script:proc -and -not $script:proc.HasExited) { & taskkill.exe /PID $script:proc.Id /T /F | Out-Null }
    }
    function Set-Running($on) {
        $build.Enabled = -not $on; $combo.Enabled = -not $on; $stop.Enabled = $on
        if ($on) { $timer.Start() } else { $timer.Stop() }
    }

    $timer = New-Object Windows.Forms.Timer
    $timer.Interval = 250
    $timer.Add_Tick({
        $script:phase += 0.45
        $wave.Invalidate()
        $done = $script:proc.HasExited
        Read-Log
        if (-not $done) { return }
        Set-Running $false
        if ($script:proc.ExitCode -eq 0) {
            $bar.Value = 4
            foreach ($s in $steps) { $s.ForeColor = Color '#35D0E5'; $s.Font = Font 11 }
            $status.Text = 'APK is on your Desktop: VoxLy.apk'
            $open.Enabled = $true
        } else {
            $status.ForeColor = Color '#FF5A5F'
            $status.Text = 'Build failed. See the last lines of the log, then try again or pick another server.'
        }
    })

    $build.Add_Click({
        $key = @($servers.Keys)[$combo.SelectedIndex]
        $script:log = Join-Path $env:TEMP "voxly-build-$(Get-Date -Format yyyyMMdd-HHmmss).log"
        $script:pos = 0
        $box.Clear(); $bar.Value = 0; $open.Enabled = $false
        foreach ($s in $steps) { $s.ForeColor = Color '#6F7AA0'; $s.Font = Font 11 }
        $status.ForeColor = $form.ForeColor; $status.Text = 'Starting...'
        $line = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Worker -Mirror $key > `"$script:log`" 2>&1"
        $script:proc = Start-Process cmd.exe -ArgumentList "/s /c `"$line`"" -WindowStyle Hidden -PassThru
        $null = $script:proc.Handle   # without this PowerShell 5.1 loses the exit code
        Set-Running $true
    })
    $stop.Add_Click({ Stop-Build; Set-Running $false; $status.Text = 'Stopped.' })
    $open.Add_Click({ Start-Process explorer.exe "/select,`"$([Environment]::GetFolderPath('Desktop'))\VoxLy.apk`"" })
    $form.Add_FormClosing({ $timer.Stop(); Stop-Build })

    [void]$form.ShowDialog()
}
catch {
    [void][Windows.Forms.MessageBox]::Show("$_", 'VoxLy builder')
}
