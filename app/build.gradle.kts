plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.fj.x3proot"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.fj.x3proot"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.compose.runtime:runtime-android:1.12.2")
    implementation("org.jetbrains.compose.foundation:foundation-android:1.12.2")
    implementation("org.jetbrains.compose.ui:ui-android:1.12.2")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc03")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.5-rc02")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:aidl:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}