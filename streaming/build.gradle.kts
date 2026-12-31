plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.fernandorodriguezg.patadeperro.streaming"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:protocol"))
    api(project(":media"))
    api(project(":protocol:rtmp"))
    api(project(":protocol:srt"))
    implementation(project(":protocol:mpegts"))
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.android) // For the main thread.
    testImplementation(kotlin("test-junit"))
    androidTestImplementation(kotlin("test-junit"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
}
