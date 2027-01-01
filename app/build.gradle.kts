import java.io.File
import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
}

// Permanent application identifier — do NOT change across updates.
val permanentApplicationId = "com.shadowtools.app"

// Versioning: GitHub Actions passes -PversionCode=${{ github.run_number }} (or VERSION_CODE env var).
// Local builds fall back to versionCode = 1.
val rawVersionCode = (project.findProperty("versionCode") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?: System.getenv("VERSION_CODE")?.trim()?.takeIf { it.isNotEmpty() }
val resolvedVersionCode = if (rawVersionCode != null) {
    rawVersionCode.toIntOrNull()?.takeIf { it > 0 }
        ?: throw GradleException("Invalid versionCode '$rawVersionCode'. Must be a positive integer.")
} else {
    1
}
val resolvedVersionName = (project.findProperty("versionName") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?: System.getenv("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "1.1.1"

// Release signing credentials are read from CI environment variables first,
// then from local rootProject/keystore.properties (never committed — see .gitignore).
val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) {
    FileInputStream(keystorePropsFile).use { keystoreProps.load(it) }
}

fun signingConfigValue(envName: String, propName: String, trimValue: Boolean = false): String? {
    val raw = System.getenv(envName) ?: keystoreProps.getProperty(propName) ?: return null
    val value = if (trimValue) raw.trim() else raw
    return value.takeIf { it.isNotEmpty() }
}

val releaseStoreFilePath = signingConfigValue("KEYSTORE_FILE", "storeFile", trimValue = true)
val releaseStorePassword = signingConfigValue("KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingConfigValue("KEY_ALIAS", "keyAlias", trimValue = true)
val releaseKeyPassword = signingConfigValue("KEY_PASSWORD", "keyPassword")

val missingReleaseSigning = buildList {
    if (releaseStoreFilePath == null) add("KEYSTORE_FILE / storeFile")
    if (releaseStorePassword == null) add("KEYSTORE_PASSWORD / storePassword")
    if (releaseKeyAlias == null) add("KEY_ALIAS / keyAlias")
    if (releaseKeyPassword == null) add("KEY_PASSWORD / keyPassword")
}

val releaseStoreFile = releaseStoreFilePath?.let { path ->
    val candidate = File(path)
    if (candidate.isAbsolute) candidate else file(path)
}
val hasValidReleaseSigning =
    missingReleaseSigning.isEmpty() && releaseStoreFile != null && releaseStoreFile.isFile

android {
    namespace = permanentApplicationId
    compileSdk = 35

    defaultConfig {
        applicationId = permanentApplicationId
        minSdk = 24
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        // Kosong sampai diisi via -PsignatureSha256=... setelah SHA-256 sertifikat rilis
        // diketahui (lihat BUILD.md langkah 2c). Selama kosong, MainActivity hanya
        // mencetak hash yang terpasang ke Logcat sekali, tidak menolak apa pun.
        buildConfigField(
            "String",
            "EXPECTED_SIGNATURE_SHA256",
            "\"${project.findProperty("signatureSha256") ?: ""}\""
        )
    }

    if (hasValidReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                // Enable v1 + v2 + v3 signing schemes for compatibility and hardening.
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
            if (hasValidReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // Build debug TETAP boleh debuggable (perilaku normal Android), tapi ini
            // tidak pernah dirilis/disebar — hanya untuk pengujian lokal.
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
}

// Fail fast if any release packaging task runs without the permanent release keystore.
// Debug signing fallback and unsigned release APKs are intentionally disallowed.
gradle.taskGraph.whenReady {
    val isReleasePackagingRequested = allTasks.any { task ->
        task.project == project && task.name in setOf(
            "assembleRelease",
            "bundleRelease",
            "packageRelease",
            "packageReleaseBundle",
            "validateSigningRelease",
            "signReleaseBundle"
        )
    }
    if (isReleasePackagingRequested && !hasValidReleaseSigning) {
        val reason = when {
            missingReleaseSigning.isNotEmpty() ->
                "Missing release signing configuration: ${missingReleaseSigning.joinToString(", ")}."
            releaseStoreFile == null || !releaseStoreFile.isFile ->
                "Release keystore file not found at: ${releaseStoreFile?.absolutePath ?: releaseStoreFilePath}."
            else ->
                "Release signing configuration is incomplete."
        }
        throw GradleException(
            "$reason Release builds must be signed with the permanent release keystore " +
                "(configure KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD env vars " +
                "or local keystore.properties). Fallback to debug/unsigned signing is disabled."
        )
    }
}

dependencies {
    // org.json.* (dipakai ShadowApi.java) sudah disediakan Android SDK sendiri
    // (android.jar) — jangan tambah dependency org.json:json eksternal, nanti
    // malah duplicate-class error saat build.
}
