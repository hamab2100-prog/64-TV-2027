plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.lagradost.cloudstream3.runtime"
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        targetSdk = 36
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.okhttp)
    // Pinned strictly to 2.13.1 matching CloudStream v4.9.1 (later versions break minSdk < 26 on Android TV)
    implementation(libs.jackson.module.kotlin)
    // Required by MainAPIKt.getJson(), AppUtils, and inlined DataStore.getKey/parseJson calls in .cs3 plugins
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.reflect)
    // Pure-Java HTML parser (~450 KB, zero AndroidX/Kotlin deps) required by scraping CS3 plugins
    implementation(libs.jsoup)
    implementation(libs.kotlinx.coroutines.android)

    // Common AndroidX/UI APIs referenced by real-world CS3 provider DEX files.
    // These dependencies are exposed to the host app class loader at runtime.
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
