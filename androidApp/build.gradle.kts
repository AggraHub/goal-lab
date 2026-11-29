import java.util.Base64
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
// Built-in sync server address, offered on the login screen: sync.url in local.properties
// (e.g. sync.url=https://goals.example.be). Without it, the login screen asks for the server address.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) } }
val syncUrl = localProps.getProperty("sync.url", "").trim()
// Release signing, from the git-ignored .env at the project root (SIGNING_* values).
// Without it, release builds are unsigned and debug builds use the local debug key.
val dotEnv: Map<String, String> = rootProject.file(".env").takeIf { it.exists() }?.readLines().orEmpty()
    .map { it.trim() }.filter { !it.startsWith("#") && "=" in it }
    .associate { it.substringBefore("=").trim() to it.substringAfter("=").trim().trim('"', '\'') }
val releaseKeystore = dotEnv["SIGNING_KEYSTORE_BASE64"]?.takeIf { it.isNotBlank() }?.let { encoded ->
    layout.buildDirectory.file("signing/release.p12").get().asFile.apply { parentFile.mkdirs(); writeBytes(Base64.getDecoder().decode(encoded)) }
}
fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "dev.littleoften.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.littleoften.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 2
        versionName = "1.1.0"
        buildConfigField("String", "SYNC_URL", quoted(syncUrl))
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = releaseKeystore
            storePassword = dotEnv.getValue("SIGNING_STORE_PASSWORD")
            keyAlias = dotEnv.getValue("SIGNING_KEY_ALIAS")
            keyPassword = dotEnv.getValue("SIGNING_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}