import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

// Files with no Android calls are taken from the Android app, so both look and behave the same.
val shared by tasks.registering(Sync::class) {
    from("../app/src/main/java") {
        include(
            "**/asr/Commands.kt", "**/asr/Dictation.kt", "**/asr/EngineConfigs.kt", "**/asr/NativeAsr.kt",
            "**/asr/Transcript.kt", "**/data/History.kt", "**/data/Palette.kt", "**/models/*.kt",
            "**/overlay/AutoListen.kt",
            "**/ui/Kit.kt", "**/ui/Logo.kt", "**/ui/Aurora.kt", "**/ui/Stage.kt", "**/ui/Voice.kt", "**/ui/Header.kt",
            "**/ui/ModelsScreen.kt",
        )
    }
    into(layout.buildDirectory.dir("shared"))
}
kotlin {
    jvmToolchain(17)
    sourceSets.main { kotlin.srcDir(shared) }
}

// Needs Rust (MSVC toolchain). The DLL is shipped beside the app.
val cargoBuild by tasks.registering(Exec::class) {
    workingDir = file("../native")
    commandLine("cargo", "build", "--release")
}
val nativeLib by tasks.registering(Copy::class) {
    dependsOn(cargoBuild)
    from("../native/target/release") { include("voxly_asr.dll") }
    into(layout.buildDirectory.dir("native/windows-x64"))
}
tasks.matching { it.name == "prepareAppResources" || it.name == "run" }.configureEach { dependsOn(nativeLib) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.json:json:20240303")
    implementation("net.java.dev.jna:jna-platform:5.15.0")
}

compose.desktop {
    application {
        mainClass = "ir.voxly.app.MainKt"
        jvmArgs += listOf("-Djava.library.path=\$APPDIR/resources", "-Xms32m", "-Xmx256m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1")
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "VoxLy"
            packageVersion = "0.3.0"
            modules("java.desktop")
            appResourcesRootDir.set(layout.buildDirectory.dir("native"))
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6f0d3c1e-8a57-4c0b-9d0f-2b7a4a1e5c33"
            }
        }
    }
}
// `gradle run` has no installed folder, so point it at the built DLL.
tasks.withType<JavaExec>().configureEach {
    systemProperty("java.library.path", layout.buildDirectory.dir("native/windows-x64").get().asFile.path)
}
