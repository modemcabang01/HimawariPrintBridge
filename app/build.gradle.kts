plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "id.himawari.printbridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.himawari.printbridge"
        minSdk = 23
        targetSdk = 35
        versionCode = 40
        versionName = "0.4.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
