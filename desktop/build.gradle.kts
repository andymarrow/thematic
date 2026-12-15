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
            "app/thematic/desktop/**", "android/**",
        )
        kotlin.exclude("app/thematic/world/Town.kt", "app/thematic/world/TownPainter.kt")
        resources.srcDir(rootProject.file("app/src/main/res/font"))
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.json:json:20250517")
    implementation("net.java.dev.jna:jna:5.15.0")
    implementation("net.java.dev.jna:jna-platform:5.15.0")
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "app.thematic.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Floofs"
            packageVersion = "1.0.0"
            copyright = "Floofs"
            description = "Little animals that live on your Mac"
            vendor = "Floofs"
            macOS {
                iconFile.set(project.file("icon/Floofs.icns"))
                bundleID = "app.thematic.mac"
                appCategory = "public.app-category.entertainment"
                infoPlist { extraKeysRawXml = "  <key>LSUIElement</key>\n  <true/>\n" }
            }
        }
    }
}
