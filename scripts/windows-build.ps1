# VoxLy APK builder for Windows 10/11 (x64). Open build-windows.cmd in the project folder.
# Everything comes from the official sources: Adoptium, Microsoft, rust-lang.org, crates.io,
# Google (Android SDK and Maven), Maven Central and gradle.org.
# It builds the project as it is on disk (update it yourself).
param([switch]$Worker)
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$root = Join-Path $env:LOCALAPPDATA 'VoxLy'

# ============================================================================
# Build: runs in a hidden second PowerShell, so the window stays responsive.
# Lines starting with "@" update the window; everything else goes to the log.
# ============================================================================
if ($Worker) {
    $ProgressPreference = 'SilentlyContinue'
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $downloads = Join-Path $root 'downloads'
    $script:running = @()

    function Say($m) { Write-Host $m }
    function Step($n, $m) { Write-Host "@step|$n"; Write-Host ''; Write-Host "== $n/5  $m ==" }
    # Native programs do not throw by themselves, so check the exit code.
    function Run($exe) {
        $ErrorActionPreference = 'Continue'   # tools write progress to stderr; only the exit code matters
        Say "> $exe $args"
        & $exe @args
        if ($LASTEXITCODE -ne 0) { throw "$exe failed with exit code $LASTEXITCODE" }
    }
    function Retry($exe) {
        for ($i = 1; ; $i++) {
            try { Run $exe @args; return }
            catch {
                if ($i -ge 10) { throw }
                Say "Failed, trying again ($i/10)..."
                Start-Sleep -Seconds 5
            }
        }
    }
    function Test-Hash($item) {
        (Test-Path $item.File) -and (Get-FileHash $item.File -Algorithm $item.Algorithm).Hash -eq $item.Hash
    }
    function Get-Size($url) {
        $headers = & { $ErrorActionPreference = 'Continue'; curl.exe -sIL --connect-timeout 30 $url }
        $found = [regex]::Matches(($headers -join "`n"), '(?im)^content-length:\s*(\d+)')
        if ($found.Count) { [long]$found[$found.Count - 1].Groups[1].Value } else { [long]0 }
    }
    function Start-Download($d) {
        $a = "-sS -L --fail --connect-timeout 30 --speed-limit 1000 --speed-time 60 -C - -o `"$($d.File)`" `"$($d.Url)`""
        $d.Process = Start-Process curl.exe -ArgumentList $a -NoNewWindow -PassThru -RedirectStandardError "$($d.File).err"
        $null = $d.Process.Handle   # without this PowerShell 5.1 loses the exit code
        $script:running += $d.Process
    }
    # Downloads all files at the same time, resumes partial ones and checks the official checksums.
    function Get-Files($items) {
        $pending = @()
        foreach ($d in $items) {
            if (Test-Hash $d) { Say "$($d.Name): already downloaded"; continue }
            Say "$($d.Name): $($d.Url)"
            $d.Total = Get-Size $d.Url
            $d.Last = if (Test-Path $d.File) { (Get-Item $d.File).Length } else { 0 }
            Start-Download $d
            $pending += $d
        }
        $clock = [Diagnostics.Stopwatch]::StartNew()
        while ($pending.Count) {
            Start-Sleep -Seconds 1
            $seconds = [Math]::Max($clock.Elapsed.TotalSeconds, 0.1); $clock.Restart()
            $left = @()
            foreach ($d in $pending) {
                $done = $d.Process.HasExited
                $size = if (Test-Path $d.File) { (Get-Item $d.File).Length } else { 0 }
                $speed = [long]([Math]::Max($size - $d.Last, 0) / $seconds); $d.Last = $size
                Say "@dl|$($d.Name)|$size|$($d.Total)|$speed"
                if (-not $done) { $left += $d; continue }
                if (Test-Hash $d) {
                    Say "$($d.Name): downloaded, checksum OK"
                    Say "@dl|$($d.Name)|$size|$size|0"
                    Remove-Item "$($d.File).err" -ErrorAction SilentlyContinue
                    continue
                }
                Get-Content "$($d.File).err" -ErrorAction SilentlyContinue | ForEach-Object { Say $_ }
                # A finished but wrong file cannot be resumed, so start it over.
                if ($d.Process.ExitCode -eq 0 -or ($d.Total -gt 0 -and $size -ge $d.Total)) {
                    Say "$($d.Name): damaged file, downloading it again"
                    Remove-Item $d.File -ErrorAction SilentlyContinue
                }
                $d.Tries++
                if ($d.Tries -ge 10) { throw "Could not download $($d.Url)" }
                Say "$($d.Name): trying again ($($d.Tries)/10)"
                Start-Sleep -Seconds 3
                Start-Download $d
                $left += $d
            }
            $pending = $left
        }
    }
    function New-Item-Download($name, $url, $algorithm, $hash, $dest) {
        @{ Name = $name; Url = $url; Algorithm = $algorithm; Hash = $hash; Dest = $dest; Tries = 0
           File = (Join-Path $downloads ([Uri]::UnescapeDataString((Split-Path $url -Leaf)))) }
    }
    # Unpacks zips (each has one top folder) at the same time.
    function Expand-All($items) {
        $jobs = foreach ($d in $items) {
            $tmp = "$($d.Dest).tmp"
            Remove-Item -Recurse -Force $tmp, $d.Dest -ErrorAction SilentlyContinue
            New-Item -ItemType Directory -Force $tmp | Out-Null
            Say "Unpacking $($d.Name) to $($d.Dest)"
            $p = Start-Process tar.exe -ArgumentList "-xf `"$($d.File)`" -C `"$tmp`"" -NoNewWindow -PassThru
            $null = $p.Handle
            $script:running += $p
            @{ Item = $d; Process = $p; Tmp = $tmp }
        }
        foreach ($j in $jobs) {
            $j.Process.WaitForExit()
            if ($j.Process.ExitCode -ne 0) { throw "Could not unpack $($j.Item.File)" }
            Move-Item (Get-ChildItem $j.Tmp | Select-Object -First 1).FullName $j.Item.Dest
            Remove-Item -Recurse -Force $j.Tmp, $j.Item.File
            Say "$($j.Item.Name): ready"
        }
    }
    function Update-Path {
        $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
            [Environment]::GetEnvironmentVariable('Path', 'User') + ";$env:USERPROFILE\.cargo\bin"
    }

    try {
        Step 1 'Checking this computer'
        foreach ($tool in 'curl.exe', 'tar.exe') {
            if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) { throw "$tool is missing. Update Windows 10/11, then run this again." }
        }
        # Remove mirror settings left by older versions of this script.
        Remove-Item Env:RUSTUP_DIST_SERVER, Env:RUSTUP_UPDATE_ROOT -ErrorAction SilentlyContinue
        $oldConfig = Join-Path $repo 'native\.cargo\config.toml'
        if ((Test-Path $oldConfig) -and (Select-String -Path $oldConfig -SimpleMatch 'replace-with = "voxly"' -Quiet)) {
            Remove-Item $oldConfig
            Say 'Removed the old crates mirror setting.'
        }
        Update-Path
        New-Item -ItemType Directory -Force $downloads | Out-Null
        $want = @()

        $jdk = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium\jdk-17*", "$root\jdk-17" -Directory -ErrorAction SilentlyContinue |
            Where-Object { Test-Path "$($_.FullName)\bin\java.exe" } | Select-Object -Last 1
        if (Test-Path "$root\jdk-17\bin\java.exe") { $jdkPath = "$root\jdk-17" }
        elseif ($jdk) { $jdkPath = $jdk.FullName }
        else {
            $jdkPath = "$root\jdk-17"
            $api = 'https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse'
            $release = Invoke-RestMethod $api
            $package = @($release)[0].binary.package
            $want += New-Item-Download 'JDK 17' $package.link SHA256 $package.checksum $jdkPath
        }
        Say "JDK: $jdkPath"

        $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
        $env:ANDROID_HOME = $sdk
        Say "Android SDK: $sdk"
        # Name, folder, file, Google's SHA-1.
        $packages = @(
            @('Android platform 35', 'platforms\android-35', 'platform-35_r02.zip', '0bb560a90a7a2cbd0dd8348224d518b638fe7949'),
            @('Build tools 34', 'build-tools\34.0.0', 'build-tools_r34-windows.zip', '62cfde1b6fcc3ad12a4d2ba1b537e752768bfd47'),
            @('Android NDK r27c', 'ndk\27.2.12479018', 'android-ndk-r27c-windows.zip', 'ac5f7762764b1f15341094e148ad4f847d050c38')
        )
        foreach ($p in $packages) {
            $name, $dir, $file, $sha1 = $p
            if (Test-Path "$sdk\$dir\source.properties") { Say "${name}: installed"; continue }
            New-Item -ItemType Directory -Force (Split-Path "$sdk\$dir") | Out-Null
            $want += New-Item-Download $name "https://dl.google.com/android/repository/$file" SHA1 $sha1 "$sdk\$dir"
        }

        # The same Gradle as gradle\wrapper\gradle-wrapper.properties, from gradle.org.
        $wrapper = Get-Content "$repo\gradle\wrapper\gradle-wrapper.properties" -Raw
        $gradleUrl = [regex]::Match($wrapper, '(?m)^distributionUrl=(\S+)').Groups[1].Value -replace '\\:', ':'
        $version = [regex]::Match($gradleUrl, 'gradle-([\d.]+)-').Groups[1].Value
        $gradleDir = "$root\gradle-$version"
        if (Test-Path "$gradleDir\bin\gradle.bat") { Say "Gradle ${version}: installed" }
        else {
            $sum = "$downloads\gradle.sha256"
            Retry curl.exe -sS -L --fail --connect-timeout 30 -o $sum "$gradleUrl.sha256"
            $want += New-Item-Download "Gradle $version" $gradleUrl SHA256 (Get-Content $sum -Raw).Trim() $gradleDir
        }

        $rustInit = $null
        if (-not (Get-Command rustup -ErrorAction SilentlyContinue)) {
            $url = 'https://static.rust-lang.org/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe'
            $sum = "$downloads\rustup-init.sha256"
            Retry curl.exe -sS -L --fail --connect-timeout 30 -o $sum "$url.sha256"
            $rustInit = New-Item-Download 'Rust installer' $url SHA256 ((Get-Content $sum -Raw).Trim() -split '\s+')[0] $null
            $want += $rustInit
        }

        # Rust on Windows links with the Microsoft C++ tools and the Windows SDK.
        $vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
        $vc = if (Test-Path $vswhere) { & $vswhere -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath }
        $winSdk = Test-Path "${env:ProgramFiles(x86)}\Windows Kits\10\Lib\*\um\x64\kernel32.lib"
        $needVc = -not ($vc -and $winSdk)
        Say "Microsoft C++ tools: $(if ($needVc) { 'will be installed' } else { 'installed' })"

        Step 2 'Downloading what is missing (all at once)'
        if ($want.Count) { Get-Files $want } else { Say 'Nothing to download.' }

        Step 3 'Installing tools'
        $vsProcess = $null
        if ($needVc) {
            $setup = "$downloads\vs_BuildTools.exe"
            Retry curl.exe -sS -L --fail --connect-timeout 30 -o $setup 'https://aka.ms/vs/17/release/vs_BuildTools.exe'
            if ((Get-AuthenticodeSignature $setup).Status -ne 'Valid') { throw 'The Visual Studio installer signature is not valid.' }
            Say 'Installing Microsoft C++ tools. Allow the Windows prompt; the installer shows its own progress.'
            $vsProcess = Start-Process $setup -Verb RunAs -PassThru -ArgumentList '--passive --wait --norestart --add Microsoft.VisualStudio.Component.VC.Tools.x86.x64 --add Microsoft.VisualStudio.Component.Windows11SDK.22621'
            $null = $vsProcess.Handle
        }
        $zips = @($want | Where-Object { $_.Dest })
        if ($zips.Count) { Expand-All $zips }
        $env:JAVA_HOME = $jdkPath

        # Accepts the Android SDK license, as the build requires.
        New-Item -ItemType Directory -Force "$sdk\licenses" | Out-Null
        if (-not (Test-Path "$sdk\licenses\android-sdk-license")) {
            Set-Content "$sdk\licenses\android-sdk-license" "`n24333f8a63b6825ea9c5514f83c2829b004d1fee" -Encoding ascii
            Say 'Accepted the Android SDK license.'
        }

        # Rust installs while the C++ tools are still installing.
        $env:CARGO_NET_RETRY = '10'
        if ($rustInit) {
            $env:RUSTUP_INIT_SKIP_PATH_CHECK = 'yes'   # allow an older MSI Rust to be installed too
            Retry $rustInit.File -y --profile minimal --default-toolchain stable
            Update-Path
        }
        $installed = & { $ErrorActionPreference = 'Continue'; rustup toolchain list 2>$null }
        if (-not ($installed -match '^stable')) { Retry rustup toolchain install stable --profile minimal }
        $env:RUSTUP_TOOLCHAIN = 'stable'
        Retry rustup target add aarch64-linux-android

        if ($vsProcess) {
            Say 'Waiting for the Microsoft C++ tools...'
            $vsProcess.WaitForExit()
            if ($vsProcess.ExitCode -eq 3010) { Say 'Windows asks for a restart. If the build fails, restart and run this again.' }
            elseif ($vsProcess.ExitCode -ne 0) { throw "The Microsoft C++ tools installer failed with exit code $($vsProcess.ExitCode)" }
        }
        if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) { Retry cargo install cargo-ndk --locked }

        Step 4 'Building the APK (the first time takes a while)'
        Push-Location $repo
        try {
            # No daemon: a daemon outlives Stop and keeps Cargo locked for the next build.
            Run "$gradleDir\bin\gradle.bat" --no-daemon --console=plain --info --build-cache --parallel `
                '-Dorg.gradle.internal.repository.max.tentatives=6' `
                '-Dorg.gradle.internal.http.connectionTimeout=60000' `
                '-Dorg.gradle.internal.http.socketTimeout=60000' assembleRelease
        } finally { Pop-Location }

        Step 5 'Copying the APK to the Desktop'
        $out = Join-Path ([Environment]::GetFolderPath('Desktop')) 'VoxLy.apk'
        Copy-Item "$repo\app\build\outputs\apk\release\app-release.apk" $out -Force
        Say "APK: $out ($([Math]::Round((Get-Item $out).Length / 1MB, 1)) MB)"
        exit 0
    }
    catch {
        Say "ERROR: $_"
        exit 1
    }
    finally {
        foreach ($p in $script:running) { if (-not $p.HasExited) { $p.Kill() } }
    }
}

# ============================================================================
# Window: the same colours, font, logo and aurora as the Android app.
# ============================================================================
try {
    Add-Type -AssemblyName System.Windows.Forms, System.Drawing
    [Windows.Forms.Application]::EnableVisualStyles()

    function Color($hex, $alpha = 255) { [Drawing.Color]::FromArgb($alpha, [Drawing.ColorTranslator]::FromHtml($hex)) }

    # Light or dark like Windows, as the app follows the system theme (values from ui\Theme.kt).
    $light = (Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize' -ErrorAction SilentlyContinue).AppsUseLightTheme -eq 1
    $c = if ($light) {
        @{ Back = '#F4F6FB'; Text = '#111A33'; Muted = '#4A5472'; Outline = '#8E97B3'; Card = '#FFFFFF'
           High = '#E8EBF5'; Primary = '#5B4BE0'; OnPrimary = '#FFFFFF' }
    } else {
        @{ Back = '#0D1230'; Text = '#EAEDF8'; Muted = '#B0B9D6'; Outline = '#6F7AA0'; Card = '#192444'
           High = '#29365F'; Primary = '#9D91FF'; OnPrimary = '#150E52' }
    }
    $cyan = '#35D0E5'; $violet = '#7C6CFF'; $red = '#FF5A5F'

    # The app's font.
    $family = New-Object Drawing.FontFamily('Segoe UI')
    try {
        $script:fonts = New-Object Drawing.Text.PrivateFontCollection
        $script:fonts.AddFontFile("$repo\app\src\main\res\font\vazirmatn.ttf")
        $family = $script:fonts.Families[0]
    } catch { }
    function Font($size, $style = 'Regular') {
        New-Object Drawing.Font($family, [single]$size, [Drawing.FontStyle]$style, [Drawing.GraphicsUnit]::Pixel)
    }
    $titleFont = Font 28 'Bold'; $headFont = Font 15 'Bold'; $textFont = Font 14; $smallFont = Font 12

    $names = 'Check this computer', 'Download', 'Install tools', 'Build the APK', 'Copy to Desktop'
    $script:step = 0; $script:state = 'ready'; $script:phase = 0.0
    $script:downloads = [ordered]@{}; $script:now = 'Press Build APK to start.'
    $script:clock = New-Object Diagnostics.Stopwatch

    $form = New-Object Windows.Forms.Form
    $form.Text = 'VoxLy builder'
    $form.ClientSize = New-Object Drawing.Size(860, 660)
    $form.FormBorderStyle = 'FixedSingle'; $form.MaximizeBox = $false
    $form.StartPosition = 'CenterScreen'
    $form.BackColor = Color $c.Back
    $flags = [Reflection.BindingFlags]'Instance, NonPublic'
    [Windows.Forms.Control].GetProperty('DoubleBuffered', $flags).SetValue($form, $true, $null)

    function New-RoundPath($x, $y, $w, $h, $r) {
        $p = New-Object Drawing.Drawing2D.GraphicsPath
        $d = 2 * $r
        $p.AddArc($x, $y, $d, $d, 180, 90)
        $p.AddArc(($x + $w - $d), $y, $d, $d, 270, 90)
        $p.AddArc(($x + $w - $d), ($y + $h - $d), $d, $d, 0, 90)
        $p.AddArc($x, ($y + $h - $d), $d, $d, 90, 90)
        $p.CloseFigure()
        $p
    }
    function Fill-Round($g, $color, $x, $y, $w, $h, $r) {
        $path = New-RoundPath $x $y $w $h $r
        $brush = New-Object Drawing.SolidBrush($color)
        $g.FillPath($brush, $path)
        $brush.Dispose(); $path.Dispose()
    }
    function Draw-Text($g, $text, $font, $hex, $x, $y, $w) {
        $brush = New-Object Drawing.SolidBrush((Color $hex))
        $format = New-Object Drawing.StringFormat([Drawing.StringFormatFlags]::NoWrap)
        $format.Trimming = 'EllipsisCharacter'
        $rect = New-Object Drawing.RectangleF($x, $y, $w, ($font.Size * 1.8))
        $g.DrawString([string]$text, $font, $brush, $rect, $format)
        $brush.Dispose(); $format.Dispose()
    }
    # ui\Aurora.kt: three soft lights that drift while work is running.
    function Draw-Glow($g, $hex, $x, $y, $turn) {
        $cx = 860 * $x + 40 * [Math]::Cos($script:phase / 4 + $turn)
        $cy = 660 * $y + 30 * [Math]::Sin($script:phase / 4 + $turn)
        $path = New-Object Drawing.Drawing2D.GraphicsPath
        $path.AddEllipse([single]($cx - 430), [single]($cy - 430), [single]860, [single]860)
        $brush = New-Object Drawing.Drawing2D.PathGradientBrush($path)
        $brush.CenterColor = Color $hex 60
        $brush.SurroundColors = [Drawing.Color[]]@((Color $hex 0))
        $g.FillPath($brush, $path)
        $brush.Dispose(); $path.Dispose()
    }
    # ui\Logo.kt: the speech bubble with moving voice bars.
    function Draw-Logo($g, $x, $y, $size) {
        $saved = $g.Save()
        $g.TranslateTransform($x, $y)
        $g.ScaleTransform(($size / 56), ($size / 56))
        $g.TranslateTransform(-26, -27)
        $p = New-Object Drawing.Drawing2D.GraphicsPath
        $p.AddLine(46, 30, 62, 30)
        $p.AddBezier(62, 30, 72, 30, 80, 38, 80, 48)
        $p.AddLine(80, 48, 80, 54)
        $p.AddBezier(80, 54, 80, 64, 72, 72, 62, 72)
        $p.AddLine(62, 72, 50, 72)
        $p.AddLine(50, 72, 35, 80)
        $p.AddLine(35, 80, 38, 69)
        $p.AddBezier(38, 69, 32, 66, 28, 60.5, 28, 54)
        $p.AddLine(28, 54, 28, 48)
        $p.AddBezier(28, 48, 28, 38, 36, 30, 46, 30)
        $p.CloseFigure()
        $brush = New-Object Drawing.Drawing2D.LinearGradientBrush(
            (New-Object Drawing.PointF(28, 30)), (New-Object Drawing.PointF(80, 80)), (Color $cyan), (Color $red))
        $blend = New-Object Drawing.Drawing2D.ColorBlend(3)
        $blend.Colors = [Drawing.Color[]]@((Color $cyan), (Color $violet), (Color $red))
        $blend.Positions = [single[]]@(0, 0.5, 1)
        $brush.InterpolationColors = $blend
        $g.FillPath($brush, $p)
        $pen = New-Object Drawing.Pen([Drawing.Color]::White, [single]4.5)
        $pen.StartCap = 'Round'; $pen.EndCap = 'Round'
        $bars = @(@(39, 42, 52), @(46, 44, 58), @(53, 48, 64), @(60, 44, 58))
        for ($i = 0; $i -lt 4; $i++) {
            $bx, $top, $bottom = $bars[$i]
            $grow = if ($script:state -eq 'running') { 3 * [Math]::Sin($script:phase * 3 + $i * 1.4) } else { 0 }
            $g.DrawLine($pen, [single]$bx, [single]($top - $grow), [single]$bx, [single]($bottom + $grow))
        }
        $pen.Width = 3
        $g.DrawLine($pen, 69, 42, 69, 60); $g.DrawLine($pen, 66, 42, 72, 42); $g.DrawLine($pen, 66, 60, 72, 60)
        $pen.Dispose(); $brush.Dispose(); $p.Dispose()
        $g.Restore($saved)
    }
    function Get-Fraction {
        if ($script:state -eq 'done') { return 1 }
        if ($script:step -eq 0) { return 0 }
        $part = 0
        if ($script:step -eq 2) {
            $have = 0; $all = 0
            foreach ($d in $script:downloads.Values) { $have += $d[0]; $all += $d[1] }
            if ($all -gt 0) { $part = [Math]::Min($have / $all, 1) }
        }
        ($script:step - 1 + $part) / 5
    }

    $form.Add_Paint({
        param($s, $e)
        $g = $e.Graphics
        $g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'ClearTypeGridFit'
        Draw-Glow $g $violet 0.05 0.12 0
        Draw-Glow $g $cyan 1 0.45 2
        Draw-Glow $g $red 0.3 1 4

        Draw-Logo $g 28 22 60
        Draw-Text $g 'VoxLy' $titleFont $c.Text 102 18 300
        Draw-Text $g 'APK builder. Builds VoxLy.apk and saves it to your Desktop.' $textFont $c.Muted 104 60 600
        if ($script:clock.Elapsed.TotalSeconds -gt 0) {
            Draw-Text $g $script:clock.Elapsed.ToString('hh\:mm\:ss') $headFont $c.Muted 760 40 90
        }

        $card = Color $c.Card 210
        Fill-Round $g $card 24 104 256 430 28
        Fill-Round $g $card 296 104 540 196 28
        Fill-Round $g $card 296 312 540 222 28

        for ($i = 0; $i -lt 5; $i++) {
            $n = $i + 1; $y = 128 + 52 * $i
            $done = $script:state -eq 'done' -or $n -lt $script:step
            $current = -not $done -and $n -eq $script:step
            $dot = if ($done) { $cyan } elseif ($current -and $script:state -eq 'failed') { $red } elseif ($current) { $c.Primary } else { $c.High }
            Fill-Round $g (Color $dot) 44 $y 30 30 15
            $mark = if ($done) { $c.Back } elseif ($current) { $c.OnPrimary } else { $c.Muted }
            Draw-Text $g $n $headFont $mark 53 ($y + 3) 24
            $ink = if ($current -or $done) { $c.Text } else { $c.Outline }
            Draw-Text $g $names[$i] $(if ($current) { $headFont } else { $textFont }) $ink 84 ($y + 4) 190
        }

        Draw-Text $g 'Downloads' $headFont $c.Text 316 116 200
        if (-not $script:downloads.Count) {
            Draw-Text $g 'Missing tools show up here with their size and speed.' $smallFont $c.Muted 316 146 500
        }
        $y = 144
        foreach ($name in $script:downloads.Keys) {
            $have, $all, $speed = $script:downloads[$name]
            Draw-Text $g $name $smallFont $c.Text 316 ($y + 2) 140
            Fill-Round $g (Color $c.High) 460 ($y + 8) 180 8 4
            if ($all -gt 0 -and $have -gt 0) {
                $width = [Math]::Max(8, [Math]::Min(180, 180 * $have / $all))
                Fill-Round $g (Color $(if ($have -ge $all) { $cyan } else { $violet })) 460 ($y + 8) $width 8 4
            }
            $info = if ($all -gt 0 -and $have -ge $all) { '{0:N0} MB, done' -f ($all / 1MB) }
                else { '{0:N0}/{1:N0} MB  {2:N1} MB/s' -f ($have / 1MB), ($all / 1MB), ($speed / 1MB) }
            Draw-Text $g $info $smallFont $c.Muted 652 ($y + 2) 180
            $y += 25
        }

        Fill-Round $g (Color $c.High) 24 550 812 8 4
        $width = 812 * (Get-Fraction)
        if ($width -ge 8) { Fill-Round $g (Color $(if ($script:state -eq 'failed') { $red } else { $violet })) 24 550 $width 8 4 }
        Draw-Text $g $script:now $textFont $(if ($script:state -eq 'failed') { $red } else { $c.Muted }) 24 566 812
    })

    $box = New-Object Windows.Forms.TextBox
    $box.SetBounds(312, 328, 512, 190)
    $box.Multiline = $true; $box.ReadOnly = $true; $box.ScrollBars = 'Both'; $box.WordWrap = $false
    $box.MaxLength = 0; $box.BorderStyle = 'None'
    $box.BackColor = Color $c.Card; $box.ForeColor = Color $c.Text
    $box.Font = New-Object Drawing.Font('Consolas', 9)
    $form.Controls.Add($box)

    # Pill buttons, like the app.
    function Add-Button($x, $w, $text, $back, $fore) {
        $b = New-Object Windows.Forms.Button
        $b.SetBounds($x, 598, $w, 44)
        $b.Text = $text; $b.Font = Font 15 'Bold'; $b.UseCompatibleTextRendering = $true
        $b.FlatStyle = 'Flat'; $b.FlatAppearance.BorderSize = 0; $b.Cursor = 'Hand'
        $b.BackColor = Color $back; $b.ForeColor = Color $fore
        $b.Region = New-Object Drawing.Region((New-RoundPath 0 0 $w 44 22))
        $form.Controls.Add($b)
        $b
    }
    $build = Add-Button 24 220 'Build APK' $c.Primary $c.OnPrimary
    $stop = Add-Button 256 120 'Stop' $c.High $c.Text
    $open = Add-Button 388 160 'Show APK' $c.High $c.Text
    $logButton = Add-Button 560 160 'Open full log' $c.High $c.Text
    $stop.Enabled = $false; $open.Enabled = $false; $logButton.Enabled = $false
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
        # Keep an unfinished last line for the next read.
        $lines = ($script:rest + $new) -split "`r?`n"
        $script:rest = $lines[-1]
        $text = New-Object Text.StringBuilder
        for ($i = 0; $i -lt $lines.Count - 1; $i++) {
            $line = $lines[$i]
            if ($line -match '^@step\|(\d)') { $script:step = [int]$Matches[1] }
            elseif ($line -match '^@dl\|([^|]+)\|(\d+)\|(\d+)\|(\d+)') {
                $script:downloads[$Matches[1]] = @([long]$Matches[2], [long]$Matches[3], [long]$Matches[4])
            }
            else {
                [void]$text.AppendLine($line)
                if ($line.Trim()) { $script:now = $line.Trim() }
                if ($line -like 'ERROR:*') { $script:error1 = $line }
            }
        }
        if ($text.Length) {
            if ($box.TextLength -gt 300000) { $box.Text = $box.Text.Substring($box.TextLength - 100000) }
            $box.AppendText($text.ToString())
        }
    }
    function Stop-Build {
        if ($script:proc -and -not $script:proc.HasExited) { & taskkill.exe /PID $script:proc.Id /T /F | Out-Null }
    }
    function Set-Running($on) {
        $build.Enabled = -not $on; $stop.Enabled = $on
        if ($on) { $script:clock.Restart(); $timer.Start() } else { $script:clock.Stop(); $timer.Stop() }
        $form.Invalidate()
    }

    $timer = New-Object Windows.Forms.Timer
    $timer.Interval = 150
    $timer.Add_Tick({
        $script:phase += 0.15
        $done = $script:proc.HasExited
        Read-Log
        if ($done) {
            if ($script:proc.ExitCode -eq 0) {
                $script:state = 'done'; $script:now = 'Done. VoxLy.apk is on your Desktop.'
                $open.Enabled = $true
            } else {
                $script:state = 'failed'
                $script:now = if ($script:error1) { $script:error1 } else { 'Build failed. Open the full log, then press Build APK again.' }
            }
            $form.Text = "VoxLy builder - $($script:state)"
            Set-Running $false
        }
        else { $form.Invalidate() }
    })

    $build.Add_Click({
        $script:log = Join-Path $env:TEMP "voxly-build-$(Get-Date -Format yyyyMMdd-HHmmss).log"
        $script:pos = 0; $script:rest = ''; $script:error1 = $null
        $script:step = 0; $script:state = 'running'; $script:now = 'Starting...'
        $script:downloads.Clear(); $box.Clear()
        $open.Enabled = $false; $logButton.Enabled = $true
        $form.Text = 'VoxLy builder - building'
        $line = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Worker > `"$script:log`" 2>&1"
        $script:proc = Start-Process cmd.exe -ArgumentList "/s /c `"$line`"" -WindowStyle Hidden -PassThru
        $null = $script:proc.Handle
        Set-Running $true
    })
    $stop.Add_Click({
        Stop-Build
        $script:state = 'ready'; $script:now = 'Stopped. Downloads continue where they left off next time.'
        $form.Text = 'VoxLy builder'
        Set-Running $false
    })
    $open.Add_Click({ Start-Process explorer.exe "/select,`"$([Environment]::GetFolderPath('Desktop'))\VoxLy.apk`"" })
    $logButton.Add_Click({ Start-Process notepad.exe "`"$script:log`"" })
    $form.Add_FormClosing({ $timer.Stop(); Stop-Build })

    [void]$form.ShowDialog()
}
catch {
    [void][Windows.Forms.MessageBox]::Show("$_", 'VoxLy builder')
}
