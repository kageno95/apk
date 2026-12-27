import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
}

// Baca keystore.properties (tidak pernah di-commit — lihat BUILD.md langkah 2)
val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
val hasSigningConfig = keystorePropsFile.exists()
if (hasSigningConfig) {
    keystoreProps.load(FileInputStream(keystorePropsFile))
}

android {
    namespace = "com.shadowtools.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shadowtools.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 3 // dinaikkan dari 2 (APK asli) karena ini build baru
        versionName = "1.1.1"
    }

    if (hasSigningConfig) {
        signingConfigs {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                // APK lama tidak pakai v1-only; set v2+v3 eksplisit sesuai checklist hardening.
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            isDebuggable = false
            if (hasSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // Build debug TETAP boleh debuggable (perilaku normal Android), tapi ini
            // tidak pernah yang kamu rilis/sebar — hanya buat kamu coba lokal.
            applicationIdSuffix = ".debug"
        }
    }

    packaging {
        resources {
            // Hilangkan metadata yang kadang bocor path source map / nama file asli.
            excludes += setOf("META-INF/*.version", "META-INF/DEPENDENCIES")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        // Kosong sampai kamu isi via -PsigSha256=... atau langsung di sini setelah
        // kamu generate keystore release dan tahu SHA-256 sertifikatnya (BUILD.md
        // langkah 4 menjelaskan cara ambil nilainya). Selama kosong, MainActivity
        // HANYA mencetak hash yang terpasang ke Logcat sekali, tidak menolak apa pun.
        buildConfigField(
            "String",
            "EXPECTED_SIGNATURE_SHA256",
            "\"${project.findProperty("signatureSha256") ?: ""}\""
        )
    }
}

dependencies {
    // org.json.* (dipakai ShadowApi.java) sudah disediakan Android SDK sendiri
    // (android.jar) — jangan tambah dependency org.json:json eksternal, nanti
    // malah duplicate-class error saat build.
}
