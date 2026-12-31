plugins {
    alias(libs.plugins.ksp)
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
    val releaseStore = providers.environmentVariable("ENFOLD_RELEASE_STORE_FILE")
    val releasePassword = providers.environmentVariable("ENFOLD_KEYSTORE_PASSWORD")
    if (releaseStore.isPresent) {
        val signing = signingConfigs.create("enfoldRelease") {
            storeFile = file(releaseStore.get())
            storeType = "PKCS12"
            storePassword = releasePassword.get()
            keyAlias = "enfold"
            keyPassword = releasePassword.get()
        }
        buildTypes.named("release") { signingConfig = signing }
    }
    buildTypes.named("release") {
        isDebuggable = false
        isMinifyEnabled = false
    }
    buildFeatures { compose = true }
}
ksp { arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path) }

dependencies {
    implementation(libs.room.runtime)
    implementation(libs.sqlite.bundled)
    implementation(libs.coroutines)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.test.json)
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
}
