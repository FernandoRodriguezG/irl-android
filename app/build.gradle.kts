plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Only the workflow that publishes previews sets these. See preview.yml.
val previewNumber = providers.environmentVariable("PREVIEW_NUMBER").orNull?.toInt()
val previewKeystore = providers.environmentVariable("PREVIEW_KEYSTORE_FILE").orNull

android {
    namespace = "io.github.fernandorodriguezg.patadeperro"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.fernandorodriguezg.patadeperro"
        minSdk = 29
        targetSdk = 36
        versionCode = previewNumber ?: 1
        versionName = "0.0.1" + if (previewNumber == null) "" else "-preview.$previewNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (previewKeystore != null) {
            create("preview") {
                storeFile = file(previewKeystore)
                storePassword = providers.environmentVariable("PREVIEW_KEYSTORE_PASSWORD").get()
                keyAlias = "preview"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // For testers: like a release, so not debuggable, but without removing or renaming code.
        create("preview") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".preview"
            matchingFallbacks += "release"
            signingConfig = signingConfigs.findByName("preview") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:protocol"))
    implementation(project(":data"))
    implementation(project(":media"))
    implementation(project(":protocol:rtmp"))
    implementation(project(":streaming"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core)
    testImplementation(kotlin("test-junit"))
    androidTestImplementation(kotlin("test-junit"))
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
}
