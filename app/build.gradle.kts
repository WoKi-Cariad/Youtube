plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "de.woki92.ytwrapper"
    compileSdk = 37

    defaultConfig {
        applicationId = "de.woki92.ytwrapper"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-poc"
    }

    // Car APIs (CarUxRestrictionsManager). Optional at runtime: the app also runs on phone/tablet emulators.
    useLibrary("android.car", false)

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.media)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.core.splashscreen)
}
