plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.island"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.island"
        minSdk = 30
        targetSdk = 35
        versionCode = 7
        versionName = "1.6"
    }
    signingConfigs {
        create("main") {
            storeFile = file("../app/uroki.keystore")
            storePassword = "uroki123"
            keyAlias = "uroki"
            keyPassword = "uroki123"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("main") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("main")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
