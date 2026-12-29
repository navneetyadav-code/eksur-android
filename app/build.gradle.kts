plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "in.eksur.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "in.eksur.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.4.1-stage5"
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
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core"))
    val media3 = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.google.guava:guava:32.1.2-android")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
