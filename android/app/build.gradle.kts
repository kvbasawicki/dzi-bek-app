plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.kvbasawicki.dziobek"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.kvbasawicki.dziobek"
        minSdk = 24
        // 34, nie 35: na Androidzie 15 target 35 wymusza rysowanie pod paskami systemu
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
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
}
