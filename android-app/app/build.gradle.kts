import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

val localProps = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

fun getConfigValue(key: String): String {
    val fromLocal = localProps.getProperty(key)?.trim()
    val fromEnv = System.getenv(key)?.trim()
    val raw = when {
        !fromLocal.isNullOrEmpty() -> fromLocal
        !fromEnv.isNullOrEmpty() -> fromEnv
        else -> ""
    }
    return raw.replace("\\", "\\\\").replace("\"", "\\\"")
}

android {
    namespace = "com.botloc.tracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.botloc.tracker"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "TELEGRAM_BOT_TOKEN", "\"${getConfigValue("TELEGRAM_BOT_TOKEN")}\"")
        buildConfigField("String", "AUTHORIZED_CHAT_ID", "\"${getConfigValue("AUTHORIZED_CHAT_ID")}\"")
        buildConfigField("String", "BACKEND_URL", "\"${getConfigValue("BACKEND_URL")}\"")
        buildConfigField("String", "APP_API_SECRET", "\"${getConfigValue("APP_API_SECRET")}\"")
    }

    buildTypes {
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.1")

    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))
    implementation("com.google.firebase:firebase-messaging")

    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
