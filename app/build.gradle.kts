import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// ---- Rust (cargo) discovery for building the vendored tinyasr engine ----
//
// Android Studio's Gradle daemon can run with a stale or minimal environment,
// so CMake's own lookups often miss cargo. This top-level script code (written
// without helper functions or non-local returns, which Gradle KTS does not
// allow) probes rustup's standard install locations and hands the absolute
// path to CMake as -DCARGO_EXE=...
//
// Overrides, in order:
//   * Gradle property:  ./gradlew -Ptalia.cargo="C:/path/to/cargo.exe"
//   * Environment var:  TALIA_CARGO
//   * local.properties: cargo.path=C:/Users/<you>/.cargo/bin/cargo.exe

val cargoProperty = providers.gradleProperty("talia.cargo").orNull?.trim()?.takeIf { it.isNotEmpty() }
val cargoEnv = System.getenv("TALIA_CARGO")?.trim()?.takeIf { it.isNotEmpty() }

val localProps = Properties()
val localPropsFile = File(rootDir, "local.properties")
if (localPropsFile.exists()) {
    runCatching { localPropsFile.inputStream().use { localProps.load(it) } }
}
val cargoFromLocal = localProps.getProperty("cargo.path")?.trim()?.takeIf { it.isNotEmpty() }

val cargoCandidates = mutableListOf<String>()
cargoProperty?.let { cargoCandidates.add(it) }
cargoEnv?.let { cargoCandidates.add(it) }
cargoFromLocal?.let { cargoCandidates.add(it) }

val isWindows = System.getProperty("os.name").lowercase().contains("windows")
val cargoNames = if (isWindows) listOf("cargo.exe", "cargo.bat", "cargo.cmd") else listOf("cargo")

// rustup's default install location: %USERPROFILE%\.cargo\bin.
// user.home is always set correctly by the JVM, even in stripped daemons.
val cargoHomeDirs = mutableListOf<String>()
System.getenv("CARGO_HOME")?.trim()?.takeIf { it.isNotEmpty() }?.let { cargoHomeDirs.add("$it/bin") }
System.getProperty("user.home")?.let { cargoHomeDirs.add("$it/.cargo/bin") }
System.getenv("USERPROFILE")?.trim()?.takeIf { it.isNotEmpty() }?.let { cargoHomeDirs.add("$it/.cargo/bin") }
for (dir in cargoHomeDirs) {
    for (name in cargoNames) {
        cargoCandidates.add(File(dir, name).absolutePath)
    }
}

// Last resort: ask the OS where cargo is (works even without PATH in CMake,
// because the Gradle daemon usually has a fuller PATH than CMake sees).
runCatching {
    val cmd = if (isWindows) listOf("cmd.exe", "/c", "where", "cargo") else listOf("which", "cargo")
    val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
    val out = proc.inputStream.readBytes().decodeToString()
    proc.waitFor()
    out
}.getOrNull()?.lineSequence()?.forEach { line ->
    val t = line.trim()
    if (t.isNotEmpty()) cargoCandidates.add(t)
}

val cargoFile: File? = cargoCandidates.map { File(it) }.firstOrNull { it.exists() }

if (cargoFile != null) {
    println("talia: cargo (Rust) found at: ${cargoFile.absolutePath}")
} else {
    val tried = cargoProperty ?: cargoEnv ?: cargoFromLocal
    if (tried != null) {
        println(
            "talia: WARNING - cargo was pointed at '$tried' (Gradle property talia.cargo, env TALIA_CARGO, " +
                "or local.properties cargo.path) but that file does not exist. Falling back to automatic discovery."
        )
    }
    println(
        "talia: cargo (Rust) was NOT found. The native tinyasr build will fail with instructions.\n" +
            "    Install Rust 1.85+ (https://rustup.rs), then run:\n" +
            "    rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android\n" +
            "    and restart Android Studio. Or point Gradle at cargo directly - add this line to local.properties:\n" +
            "    cargo.path=C:/Users/<you>/.cargo/bin/cargo.exe"
    )
}

android {
    namespace = "com.talia.voice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.talia.voice"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                // Hand the discovered cargo path straight to CMake so it does
                // not depend on the (often broken) daemon environment at all.
                cargoFile?.let { cargo ->
                    arguments += "-DCARGO_EXE=${cargo.absolutePath}"
                }
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("../cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    testImplementation("junit:junit:4.13.2")
}
