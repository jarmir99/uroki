plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.uroki"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.uroki"
        minSdk = 30
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }
    // Один и тот же ключ для всех сборок — чтобы новые версии ставились поверх старой
    signingConfigs {
        create("uroki") {
            storeFile = file("uroki.keystore")
            storePassword = "uroki123"
            keyAlias = "uroki"
            keyPassword = "uroki123"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("uroki")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("uroki")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
