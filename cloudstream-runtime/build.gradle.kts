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
    // CloudStream binary-compatibility host Activity superclass used by legacy CS3 plugins.
    implementation(libs.androidx.appcompat)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.okhttp)
    // Pinned strictly to 2.13.1 matching CloudStream v4.9.1 (later versions break minSdk < 26 on Android TV)
    implementation(libs.jackson.module.kotlin)
    // Required by MainAPIKt.getJson(), AppUtils, and inlined DataStore.getKey/parseJson calls in .cs3 plugins
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.reflect)
    // Pure-Java HTML parser (~450 KB, zero AndroidX/Kotlin deps) required by scraping CS3 plugins
    implementation(libs.jsoup)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
