plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
}
kotlin {
    android {
        namespace = "com.enfold.studio.shared"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
}
