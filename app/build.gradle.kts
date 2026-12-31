import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// ---- Rust (cargo) discovery for building the vendored tinyasr engine ----
//
// Android Studio's Gradle daemon can run with a stale or minimal PATH, and
// CMake's $ENV{...} lookups inherit that environment, so cargo often can't be
// found even right after installing Rust. We therefore probe rustup's standard
// install locations through JVM/system properties (independent of environment
// variables) before falling back to a PATH lookup.
//
// Overrides, in order:
//   * Gradle property:  ./gradlew -Ptalia.cargo="C:\path\to\cargo.exe"
//   * Environment var:  TALIA_CARGO
//   * local.properties: cargo.path=C:\path\to\cargo.exe
fun findCargoExe(): String? {
    providers.gradleProperty("talia.cargo").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { p ->
        if (File(p).exists()) return File(p).absolutePath
        println("talia: WARNING -Ptalia.cargo=$p does not exist")
    }
    System.getenv("TALIA_CARGO")?.trim()?.takeIf { it.isNotEmpty() }?.let { p ->
        if (File(p).exists()) return File(p).absolutePath
    }
    File(rootDir, "local.properties").takeIf { it.exists() }?.let { propsFile ->
        runCatching {
            val props = java.util.Properties()
            propsFile.inputStream().use { props.load(it) }
            props.getProperty("cargo.path")?.trim()?.takeIf { it.isNotEmpty() }?.let { p ->
                val f = File(p)
                if (f.exists()) return f.absolutePath
                println("talia: WARNING local.properties cargo.path=$p does not exist")
            }
        }
    }

    val isWindows = System.getProperty("os.name").lowercase().contains("windows")
    val exeNames = if (isWindows) listOf("cargo.exe", "cargo.bat", "cargo.cmd") else listOf("cargo")
    val home = System.getProperty("user.home")

    val dirs = mutableListOf<String>()
    System.getenv("CARGO_HOME")?.trim()?.takeIf { it.isNotEmpty() }?.let { dirs.add("$it${File.separator}bin") }
    System.getenv("USERPROFILE")?.trim()?.takeIf { it.isNotEmpty() }?.let { dirs.add("$it${File.separator}.cargo${File.separator}bin") }
    System.getenv("HOME")?.trim()?.takeIf { it.isNotEmpty() }?.let { dirs.add("$it/.cargo/bin") }
    // user.home is always set correctly by the JVM, even in daemons with a
    // stripped environment — this is the primary probe.
    dirs.add("$home${File.separator}.cargo${File.separator}bin")

    for (dir in dirs) {
        for (name in exeNames) {
            val f = File(dir, name)
            if (f.exists()) return f.absolutePath
        }
    }
    return runCatching {
        val cmd = if (isWindows) listOf("cmd.exe", "/c", "where", "cargo") else listOf("which", "cargo")
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = proc.inputStream.readBytes().decodeToString()
        proc.waitFor()
        out.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && File(it).exists() }
    }.getOrNull()
}

val cargoExe = findCargoExe()
if (cargoExe != null) {
    println("talia: cargo (Rust) found at: $cargoExe")
} else {
    println(
        "talia: cargo (Rust) was NOT found. The native tinyasr build will fail with instructions.\n" +
            "    Install Rust 1.85+ (https://rustup.rs), then:\n" +
            "    rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android\n" +
            "    and restart Android Studio. Or point Gradle at cargo directly:\n" +
            "    add  cargo.path=C:\\Users\\<you>\\.cargo\\bin\\cargo.exe  to local.properties"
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
                cargoExe?.also { cargo ->
                    arguments += "-DCARGO_EXE=$cargo"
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
