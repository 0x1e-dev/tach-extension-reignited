plugins {
    id("com.android.library")
}

android {
    compileSdk = AndroidConfig.compileSdk

    defaultConfig {
        minSdk = AndroidConfig.minSdk
    }

    namespace = "eu.kanade.tachiyomi.extension.core"

    sourceSets {
        named("main") {
            manifest.srcFile("AndroidManifest.xml")
            res.directories.clear()
            res.directories.add("res")
        }
    }

    buildFeatures {
        resValues = false
        shaders = false
    }
}
