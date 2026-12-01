plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val muxAbi = providers.gradleProperty("muxAbi").orElse("arm64-v8a").get()
require(muxAbi in setOf("arm64-v8a", "universal")) { "Invalid muxAbi: $muxAbi" }
android {
    namespace = "com.meustreammux.android"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.meustreammux.android"
        minSdk = 26
        targetSdk = 34
        versionCode = 10400
        versionName = "1.4.0"
        ndk {
            abiFilters += "arm64-v8a"
            if (muxAbi == "universal") abiFilters += "armeabi-v7a"
        }
    }
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/lib*.so" } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
