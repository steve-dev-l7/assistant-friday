import com.android.testing.utils.parseMinorApiFromHash
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

configurations.all {
    resolutionStrategy {
        force("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        force("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    }
}

android {
    namespace = "com.example.friday"
    compileSdk {
        version = release(37){
            minorApiLevel = 1
        }

    }

    buildFeatures {

        compose = true
    }


    defaultConfig {
        applicationId = "com.example.friday"
        minSdk = 28
        targetSdk = 37
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk{
            //noinspection ChromeOsAbiSupport
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    //noinspection UseTomlInstead
    implementation("com.alphacephei:vosk-android:0.3.75")
    //noinspection UseTomlInstead
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    //noinspection UseTomlInstead
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    //noinspection UseTomlInstead
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    //noinspection UseTomlInstead
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    //noinspection UseTomlInstead
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    //noinspection UseTomlInstead
    implementation("org.eclipse.paho:org.eclipse.paho.android.service:1.1.1")
    //noinspection UseTomlInstead
    implementation("com.google.mlkit:translate:17.0.3")
    //noinspection UseTomlInstead
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    //noinspection UseTomlInstead
    implementation("androidx.compose.ui:ui")
    //noinspection UseTomlInstead
    implementation("androidx.compose.foundation:foundation")
    //noinspection UseTomlInstead
    implementation("androidx.compose.animation:animation")
}