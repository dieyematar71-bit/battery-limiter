plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.matar.batterylimiter"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.matar.batterylimiter"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            // Keystore personnelle, incluse dans le dépôt pour que chaque build
            // soit signé avec la même clé (permet les mises à jour sans désinstaller).
            storeFile = rootProject.file("keystore/release.jks")
            storePassword = "batterylimiter"
            keyAlias = "release"
            keyPassword = "batterylimiter"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
