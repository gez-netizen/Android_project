import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "com.findit.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.findit.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    val localProperties = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            file.inputStream().use(::load)
        }
    }

    fun signingProp(localKey: String, envKey: String): String? {
        return localProperties.getProperty(localKey)?.trim()?.takeIf { it.isNotEmpty() }
            ?: System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }
    }

    val releaseStoreFilePath = signingProp("releaseStoreFile", "FINDIT_RELEASE_STORE_FILE")
    val releaseStorePassword = signingProp("releaseStorePassword", "FINDIT_RELEASE_STORE_PASSWORD")
    val releaseKeyAlias = signingProp("releaseKeyAlias", "FINDIT_RELEASE_KEY_ALIAS")
    val releaseKeyPassword = signingProp("releaseKeyPassword", "FINDIT_RELEASE_KEY_PASSWORD")
    val resolvedReleaseKeystore = releaseStoreFilePath?.let { path ->
        val candidate = file(path)
        if (candidate.isAbsolute) candidate else rootProject.file(path)
    }
    val hasReleaseSigning =
        resolvedReleaseKeystore != null &&
            resolvedReleaseKeystore.exists() &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = resolvedReleaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    } else {
        logger.lifecycle(
            "FindIt release signing is not configured (provide releaseStoreFile, releaseStorePassword, " +
                "releaseKeyAlias, releaseKeyPassword in local.properties or FINDIT_RELEASE_* env vars); " +
                "release builds will remain unsigned.",
        )
    }

    buildTypes {
        debug {
            val useFirebaseEmulator =
                (project.findProperty("useFirebaseEmulator") as? String)?.toBooleanStrictOrNull() ?: true
            val enableCloudStorage =
                (project.findProperty("enableCloudStorage") as? String)?.toBooleanStrictOrNull() ?: true
            val emulatorHost =
                (project.findProperty("firebaseEmulatorHost") as? String)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "10.0.2.2"
            val escapedHost = emulatorHost.replace("\\", "\\\\").replace("\"", "\\\"")
            buildConfigField("boolean", "USE_FIREBASE_EMULATOR", useFirebaseEmulator.toString())
            buildConfigField("boolean", "ENABLE_CLOUD_STORAGE", enableCloudStorage.toString())
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"$escapedHost\"")
        }
        release {
            val enableCloudStorage =
                (project.findProperty("enableCloudStorage") as? String)?.toBooleanStrictOrNull() ?: false
            buildConfigField("boolean", "USE_FIREBASE_EMULATOR", "false")
            buildConfigField("boolean", "ENABLE_CLOUD_STORAGE", enableCloudStorage.toString())
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.messaging)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.bcrypt)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
}
