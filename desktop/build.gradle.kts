import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

// The animals, their engine, battles and the world's stories are the phone app's own code, compiled
// here unchanged. Only Pocketville's town (which reads the phone's settings) stays on the phone.
val phone = rootProject.file("app/src/main/java")
sourceSets {
    main {
        kotlin.srcDir(phone)
        kotlin.include(
            "app/thematic/character/**", "app/thematic/engine/**", "app/thematic/battle/**", "app/thematic/world/**",
            "app/thematic/ui/**", "app/thematic/core/**", "app/thematic/net/**", "app/thematic/share/**",
            "app/thematic/system/**", "app/thematic/R.kt", "app/thematic/BuildConfig.kt", "app/thematic/desktop/**", "app/thematic/mall/**",
            "android/**", "androidx/**",
        )
        // The phone's overlay, accessibility service and widget stay on the phone; the Mac has its own stand-ins
        // (desktop/src/.../app/thematic/system/MacSystem.kt and friends, named so they never collide with these).
        kotlin.exclude(
            "app/thematic/system/AnchorScanner.kt", "app/thematic/system/BootReceiver.kt", "app/thematic/system/EventHub.kt",
            "app/thematic/system/KeepOn.kt", "app/thematic/system/OverlayService.kt", "app/thematic/system/SquadWidget.kt",
            "app/thematic/system/Stage.kt", "app/thematic/system/ThematicAccessibilityService.kt",
            "app/thematic/core/Health.kt", "app/thematic/core/QuietA11y.kt", "app/thematic/ui/Platform.kt",
            "app/thematic/ui/PhonePicture.kt", "app/thematic/system/PhoneVoice.kt",
            "app/thematic/share/Sharer.kt",
        )
        kotlin.srcDir(layout.buildDirectory.dir("generated/buildconfig"))
        resources.srcDir(rootProject.file("app/src/main/res/font"))
        resources.srcDir("icon")
    }
}

// The Supabase project the app talks to: local.properties (supabase.url / supabase.anonKey) on a computer,
// SUPABASE_URL / SUPABASE_ANON_KEY in the build's environment on GitHub. Never committed.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun setting(prop: String, env: String): String =
    (System.getenv(env) ?: localProps.getProperty(prop) ?: "").trim().replace("\"", "")
val macVersion = "1.3.1"
// the Mac app's update number: one more each release (the website's app.json "mac" line says the newest)
val macCode = 10
// the same for Windows (app.json's "windows" line); the Windows app is built on Windows, the Mac app on a Mac
val winVersion = "1.2.1"
val winCode = 6
// the same for Linux (app.json's "linux" line); the Linux app is built on Linux
val linuxVersion = "1.4.1"
val linuxCode = 8
val onWindows = System.getProperty("os.name").lowercase().startsWith("windows")
val onLinux = System.getProperty("os.name").lowercase().contains("linux")
val appVersion = if (onWindows) winVersion else if (onLinux) linuxVersion else macVersion
val appCode = if (onWindows) winCode else if (onLinux) linuxCode else macCode

val buildConfig by tasks.registering {
    val out = layout.buildDirectory.dir("generated/buildconfig/app/thematic")
    val url = setting("supabase.url", "SUPABASE_URL")
    val key = setting("supabase.anonKey", "SUPABASE_ANON_KEY")
    inputs.property("url", url); inputs.property("key", key); inputs.property("version", appVersion); inputs.property("code", appCode)
    outputs.dir(out)
    doLast {
        val f = out.get().file("BuildConfig.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package app.thematic\n\n" +
                "object BuildConfig {\n" +
                "    const val SUPABASE_URL = \"$url\"\n" +
                "    const val SUPABASE_KEY = \"$key\"\n" +
                "    const val VERSION_NAME = \"$appVersion\"\n" +
                "    const val VERSION_CODE = $appCode\n" +
                "    const val DEBUG = false\n" +
                "    const val APPLICATION_ID = \"app.thematic\"\n" +
                "}\n",
        )
    }
}
tasks.named("compileKotlin") { dependsOn(buildConfig) }

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.androidx.navigation:navigation-compose:2.9.0-rc01")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.3")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.3")
    implementation("org.json:json:20250517")
    implementation("net.java.dev.jna:jna:5.15.0")
    implementation("net.java.dev.jna:jna-platform:5.15.0")
    testImplementation(kotlin("test"))
    @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
    testImplementation(compose.uiTest)
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "app.thematic.desktop.MainKt"
        // to find the AppKit window under a Java window (the floofs' see-through layer); Windows needs none of it
        if (!onWindows && !onLinux) jvmArgs += listOf(
            "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
        )
        // Linux: AWT window class + a small heap (the floofs need little; the default heap made it look heavy)
        // (a heap that starts small and gives back what it no longer needs: the floofs keep little for long)
        if (onLinux) jvmArgs += listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED", "-XX:+UseSerialGC", "-Xms32m", "-Xmx320m",
            "-XX:MinHeapFreeRatio=15", "-XX:MaxHeapFreeRatio=35",
            // if Java itself ever falls over, its report goes out of the way (not into the home folder, where Floofs
            // is opened from)
            "-XX:ErrorFile=/tmp/floofs-crash-%p.log", "-XX:-CreateCoredumpOnCrash")
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Floofs"
            packageVersion = appVersion
            copyright = "Floofs"
            description = if (onWindows) "Little animals that live on your PC" else "Little animals that live on your Mac"
            vendor = "Floofs"
            // Windows: Floofs.exe's own icon (the installer is made by desktop/installer/windows/Floofs.iss)
            windows {
                iconFile.set(project.file("icon/Floofs.ico"))
                menuGroup = "Floofs"
                perUserInstall = true
                upgradeUuid = "CDE87443-5153-4085-B28B-E6103FFF1C41"
            }
            macOS {
                iconFile.set(project.file("icon/Floofs.icns"))
                bundleID = "app.thematic.mac"
                appCategory = "public.app-category.entertainment"
                // floofs://auth and floofs://unlocked bring the browser back to the app after signing in or paying
                infoPlist {
                    extraKeysRawXml = """
                        |  <key>CFBundleURLTypes</key>
                        |  <array>
                        |    <dict>
                        |      <key>CFBundleURLName</key>
                        |      <string>app.thematic.mac</string>
                        |      <key>CFBundleURLSchemes</key>
                        |      <array><string>floofs</string></array>
                        |    </dict>
                        |  </array>
                        |  <key>NSMicrophoneUsageDescription</key>
                        |  <string>So you can talk with your floofs.</string>
                    """.trimMargin() + "\n"
                }
            }
        }
    }
}

// Each test class starts the app afresh, as a real launch does: the app keeps its settings, wardrobe and pass in
// singletons, and one class's leftovers (a squad, a worn hat, an account) shouldn't steer the next one's floofs.
tasks.withType<Test>().configureEach {
    forkEvery = 1
    // on a Linux build machine the tests see the Mac's screens, as before Linux had its own (a test that wants
    // Windows' or Linux' sets floofs.os itself)
    if (onLinux) systemProperty("floofs.os", "none")
}
