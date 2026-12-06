// A minimal app that uses softfog core the way real apps do, so CI builds the library together
// with AboutLibraries' plugin and the manifest merge. Never released.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.aboutlibraries.android)
}

android {
    namespace = "app.softfog.sample"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        applicationId = "app.softfog.sample"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("int", "BUILD_RUN", (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toIntOrNull()?.toString() ?: "0")
        buildConfigField("String", "COMMIT", "\"${System.getenv("GITHUB_SHA") ?: ""}\"")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
}
