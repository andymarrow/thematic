import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Supabase project for sign-in and collecting. Set in local.properties (never committed):
//   supabase.url=https://<project>.supabase.co
//   supabase.anonKey=<the project's publishable or anon key>
// Left empty, the app builds and runs with collecting switched off.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun setting(name: String): String =
    (localProps.getProperty(name) ?: providers.gradleProperty(name).orNull ?: "").trim().replace("\"", "")

// The release key: FLOOFS_KEYSTORE and FLOOFS_KEYSTORE_PASSWORD in the environment (what the
// release workflow sets), or release.keystore and release.password in local.properties.
val releaseKey: File? = (System.getenv("FLOOFS_KEYSTORE") ?: setting("release.keystore")).trim()
    .takeIf { it.isNotEmpty() }
    ?.let { File(it).takeIf { f -> f.isAbsolute } ?: rootProject.file(it) }
    ?.takeIf { it.exists() }
val releasePassword: String = System.getenv("FLOOFS_KEYSTORE_PASSWORD") ?: setting("release.password")
val releaseAlias: String = System.getenv("FLOOFS_KEY_ALIAS") ?: setting("release.alias").ifEmpty { "floofs" }

android {
    namespace = "app.thematic"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.thematic"
        minSdk = 26
        targetSdk = 36
        versionCode = 26
        versionName = "0.12.1"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "SUPABASE_URL", "\"${setting("supabase.url")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${setting("supabase.anonKey")}\"")
    }

    signingConfigs {
        // Test builds are signed with the shared debug key in the repo so every
        // build can be installed over the previous one. Never for anything people install.
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The release key is never in the repository (see RELEASING.md).
        if (releaseKey != null) create("release") {
            storeFile = releaseKey
            storePassword = releasePassword
            keyAlias = releaseAlias
            keyPassword = releasePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (releaseKey != null) signingConfigs.getByName("release") else null
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.animation.ExperimentalSharedTransitionApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("shots.dir", rootProject.file("app/screenshots").absolutePath)
            }
        }
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-service:2.9.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.44.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.44.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// A release that people install is never signed with the debug key, and never left unsigned.
tasks.matching { it.name == "packageRelease" || it.name == "signReleaseBundle" }.configureEach {
    doFirst {
        if (releaseKey == null || releasePassword.isEmpty()) {
            throw GradleException("No release key: set FLOOFS_KEYSTORE and FLOOFS_KEYSTORE_PASSWORD (see RELEASING.md).")
        }
    }
}
