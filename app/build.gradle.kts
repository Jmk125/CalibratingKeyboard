plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.0.21"
}

android {
    namespace = "com.calibratingkeyboard.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.calibratingkeyboard.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }

    // Optional stable signing key, supplied by CI from a private secret (never committed). With a
    // stable key, each new build installs over the old one and keeps your calibration. Without it,
    // Android's auto-generated debug key is used, which changes between CI builds.
    val ciKeystore = System.getenv("KEYSTORE_PATH")
    if (ciKeystore != null) {
        signingConfigs.getByName("debug") {
            storeFile = file(ciKeystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core"))
}
