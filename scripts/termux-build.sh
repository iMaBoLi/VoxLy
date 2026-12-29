#!/data/data/com.termux/files/usr/bin/bash
# Builds the VoxLy APK on the phone, inside Termux (arm64). Installs everything it needs.
set -euo pipefail

main() {
    [ -n "${PREFIX:-}" ] && [ "$(uname -m)" = aarch64 ] || { echo "Run this in Termux on a 64-bit ARM phone."; exit 1; }

    local repo="$HOME/VoxLy" sdk="$HOME/android-sdk" log="$HOME/voxly-build.log"
    exec 3>&1 >"$log" 2>&1 </dev/null
    trap 'tail -n 50 "$log" >&3; echo "Build failed. Full log: $log" >&3' ERR
    step() { echo "> $*" >&3; }
    termux-wake-lock || true

    step "1/5 Installing packages"
    export DEBIAN_FRONTEND=noninteractive
    local apt=(apt-get -y -o Dpkg::Options::=--force-confold)
    "${apt[@]}" update
    "${apt[@]}" upgrade
    "${apt[@]}" install git curl unzip binutils openjdk-17 rust aapt2
    export JAVA_HOME="$PREFIX/lib/jvm/java-17-openjdk" ANDROID_HOME="$sdk"

    step "2/5 Installing the Android SDK"
    local tools="$sdk/cmdline-tools/latest"
    if [ ! -f "$tools/bin/sdkmanager" ]; then
        mkdir -p "$sdk/cmdline-tools"
        curl -fL -o "$sdk/tools.zip" https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
        rm -rf "$sdk/cmdline-tools/cmdline-tools" "$tools"
        unzip -q "$sdk/tools.zip" -d "$sdk/cmdline-tools"
        mv "$sdk/cmdline-tools/cmdline-tools" "$tools"
        rm "$sdk/tools.zip"
    fi
    # `yes` dies with SIGPIPE when sdkmanager exits, so pipefail is off for this line.
    (set +o pipefail; yes | sh "$tools/bin/sdkmanager" --licenses)
    sh "$tools/bin/sdkmanager" "platforms;android-35" "build-tools;34.0.0"

    step "3/5 Getting the source"
    if [ -d "$repo/.git" ]; then
        git -C "$repo" pull --ff-only
    else
        git clone --depth 1 https://github.com/iMaBoLi/VoxLy "$repo"
    fi

    step "4/5 Building the speech engine"
    local jni="$repo/app/src/main/jniLibs/arm64-v8a" lib
    (cd "$repo/native" && cargo build --release)
    rm -rf "$jni" && mkdir -p "$jni"
    cp "$repo/native/target/release/libvoxly_asr.so" "$jni/"
    # Ship any Termux library the engine links to; the phone's own libraries are not in $PREFIX.
    for lib in $(readelf -d "$jni/libvoxly_asr.so" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p'); do
        case "$lib" in libc.so | libm.so | libdl.so | liblog.so) continue ;; esac
        if [ -f "$PREFIX/lib/$lib" ]; then cp -L "$PREFIX/lib/$lib" "$jni/"; fi
    done

    step "5/5 Building the APK"
    # Google's aapt2 is x86-only, so Termux's own is used. The engine is already built above.
    (cd "$repo" && sh gradlew --no-daemon assembleRelease -PprebuiltNative \
        -Pandroid.aapt2FromMavenOverride="$PREFIX/bin/aapt2")

    local out="$HOME"
    [ -d "$HOME/storage/downloads" ] || { echo y | termux-setup-storage; sleep 10; } || true
    if [ -w "$HOME/storage/downloads" ]; then out="$HOME/storage/downloads"; fi
    cp "$repo/app/build/outputs/apk/release/app-release.apk" "$out/VoxLy.apk"
    echo "APK: $out/VoxLy.apk" >&3
}

main "$@"
