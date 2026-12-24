plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.nuc.mir01"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.nuc.mir01"
        minSdk = 23
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "2").toInt()
        versionName = "1.2"
    }

    signingConfigs {
        create("release") {
            storeFile = file("nuc-release.jks")
            storePassword = System.getenv("NUC_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("NUC_KEY_ALIAS")
            keyPassword = System.getenv("NUC_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
