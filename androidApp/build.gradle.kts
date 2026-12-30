plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}
android {
    namespace = "com.enfold.studio"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.enfold.studio"
        minSdk = 26
        targetSdk = 36
        versionName = "0.0.1"
        versionCode = 1
    }
    buildFeatures { compose = true }
}
dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
}
