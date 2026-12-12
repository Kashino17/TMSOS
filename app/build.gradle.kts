plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.tms.os.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tms.os.launcher"
        minSdk = 28
        targetSdk = 35
        versionCode = 49
        versionName = "5.13.0"
    }

    buildTypes {
        release {
            // -PfullNames builds an APK with readable names: the one to record the baseline profile with
            // (src/main/baseline-prof.txt, see README "Flüssigkeit").
            val fullNames = project.hasProperty("fullNames")
            isMinifyEnabled = !fullNames
            isShrinkResources = !fullNames
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ""
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.window:window:1.5.1")
    // Hands the baseline profile to Android after an installation from a file (no Play Store involved).
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Notes: "Dokumente scannen" (Google's document scanner from Play services).
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")
}
