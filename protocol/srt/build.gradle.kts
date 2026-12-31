import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin on purpose: protocol code must be testable without Android.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        // Newer Java functions do not exist on Android 10, and nothing else would notice before the app crashes.
        freeCompilerArgs.add("-Xjdk-release=11")
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    testImplementation(kotlin("test"))
    testImplementation(project(":core:protocol"))
    testImplementation(libs.jazzer.junit)
}

tasks.test {
    useJUnitPlatform()
}
