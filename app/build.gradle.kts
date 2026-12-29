import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

fun resolveEnvValue(key: String, defaultValue: String): String {
    val prop = project.findProperty(key)?.toString()?.trim()
    if (!prop.isNullOrEmpty()) return prop
    val envVar = System.getenv(key)?.trim()
    if (!envVar.isNullOrEmpty()) return envVar
    val dotEnv = rootProject.file(".env")
    if (dotEnv.exists()) {
        val props = Properties()
        dotEnv.inputStream().use { props.load(it) }
        val v = props.getProperty(key)?.trim()
        if (!v.isNullOrEmpty()) return v
    }
    return defaultValue
}

val traccarDefaultUrl = resolveEnvValue("TRACCAR_DEFAULT_URL", "https://demo.traccar.org")
    .trimEnd('/')
    .replace("\"", "\\\"")

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.viewtrack.gpsflt"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "ViewTrack VT1"

        buildConfigField("String", "TRACCAR_DEFAULT_URL", "\"$traccarDefaultUrl\"")
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material3.window.size)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.osmdroid.android)

    debugImplementation(libs.androidx.ui.tooling)
}
