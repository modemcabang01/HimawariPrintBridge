plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Versi bisa disuplai CI: gradle assembleRelease -PappVersionCode=123 -PappVersionName=0.5.4
val appVersionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 54
val appVersionName = (project.findProperty("appVersionName") as String?) ?: "0.5.4"

// Kunci rilis dibaca dari environment (GitHub Secrets). Jika tidak ada, build release tetap jalan tetapi TIDAK ditandatangani.
val ksPath: String? = System.getenv("KEYSTORE_PATH")
val ksPassword: String? = System.getenv("KEYSTORE_PASSWORD")
val ksAlias: String? = System.getenv("KEY_ALIAS")
val ksKeyPassword: String? = System.getenv("KEY_PASSWORD") ?: ksPassword
val hasSigning = !ksPath.isNullOrBlank() && file(ksPath).exists() &&
    !ksPassword.isNullOrBlank() && !ksAlias.isNullOrBlank()

android {
    namespace = "id.himawari.printbridge"
    compileSdk = 35
    buildFeatures { buildConfig = true }
    defaultConfig {
        applicationId = "id.himawari.printbridge"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }
    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = file(ksPath!!)
                storePassword = ksPassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
}
