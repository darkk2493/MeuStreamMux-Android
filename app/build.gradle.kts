plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val muxAbi = providers.gradleProperty("muxAbi").orElse("universal").get()
require(muxAbi in setOf("arm64-v8a", "universal")) { "Invalid muxAbi: $muxAbi" }
android {
    namespace = "com.meustreammux.android"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.meustreammux.android.player"
        minSdk = 26
        targetSdk = 34
        versionCode = 20000
        versionName = "2.0.0-tv-beta"
        ndk {
            abiFilters += "arm64-v8a"
            if (muxAbi == "universal") abiFilters += "armeabi-v7a"
        }
    }
    val releaseStore = providers.environmentVariable("MUX_RELEASE_KEYSTORE").orNull
    signingConfigs {
        create("preview") {
            storeFile = file("signing/preview.p12")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "meustreammux-preview"
            keyPassword = "android"
        }
        if (releaseStore != null) {
            create("officialRelease") {
                storeFile = file(releaseStore)
                storePassword = providers.environmentVariable("MUX_RELEASE_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("MUX_RELEASE_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("MUX_RELEASE_KEY_PASSWORD").get()
            }
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".preview"
            signingConfig = signingConfigs.getByName("preview")
        }
        getByName("release") {
            signingConfig = signingConfigs.findByName("officialRelease")
        }
    }
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/lib*.so" } }
    sourceSets.getByName("main").apply {
        assets.setSrcDirs(emptyList<String>())
        jniLibs.setSrcDirs(emptyList<String>())
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val media3 = "1.4.1"
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
}
