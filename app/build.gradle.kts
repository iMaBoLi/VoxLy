plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "ir.voxly.app"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.imaboli.voxly"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.2.3"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // ponytail: debug key so the release APK installs directly; use a real keystore before publishing to a store
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }   // no checks during the release build, it is much faster
}

// Needs: rustup target add aarch64-linux-android && cargo install cargo-ndk
val cargoBuild by tasks.registering(Exec::class) {
    workingDir = rootProject.file("native")
    environment("ANDROID_NDK_HOME", android.ndkDirectory.absolutePath)
    commandLine(
        "cargo", "ndk", "-t", "arm64-v8a", "--platform", "26",
        "-o", file("src/main/jniLibs").absolutePath, "build", "--release",
    )
}
// scripts/termux-build.sh builds the library itself and passes -PprebuiltNative
if (!project.hasProperty("prebuiltNative")) {
    tasks.named("preBuild") { dependsOn(cargoBuild) }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.coroutines)
}
