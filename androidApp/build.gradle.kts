plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}
val includeLocalAi = providers.gradleProperty("enfoldLocalAi").orNull == "true"
val reAlignedPreview = providers.gradleProperty("enfoldReAlignedTest").orNull == "true"
val speechPreview = providers.gradleProperty("enfoldSpeechTest").orNull == "true"
val perfRevision = providers.gradleProperty("enfoldPerfRevision").orElse("local").get()
require(perfRevision == "local" || perfRevision.matches(Regex("[a-f0-9]{7,40}"))) {
    "Use a Git commit SHA for enfoldPerfRevision."
}
require(!(includeLocalAi && reAlignedPreview)) { "Use one optional AI profile at a time." }
val llamaRevision = "c5d32a1369bd50305e1371f745d0068dea36de29"
android {
    namespace = "com.enfold.studio"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.enfold.studio"
        minSdk = 26
        targetSdk = 36
        versionName = "0.0.1"
        versionCode = 1
        buildConfigField("String", "PERF_REVISION", "\"$perfRevision\"")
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
    buildTypes.create("preview") {
        initWith(buildTypes.getByName("release"))
        signingConfig = signingConfigs.getByName("debug")
        isDebuggable = false
        matchingFallbacks += listOf("release")
    }
    if (speechPreview) {
        sourceSets.getByName("preview").assets.srcDir("src/speechPreview/assets")
        require(file("src/speechPreview/assets/vosk-model-small-cn-0.22.zip").length() == 43898754L) {
            "Run scripts/prepare-test-speech.sh first."
        }
    }
    if (includeLocalAi || reAlignedPreview) {
        if (includeLocalAi) assetPacks += setOf(":local_ai")
        if (reAlignedPreview) {
            sourceSets.getByName("preview").assets.srcDir("src/reAlignedPreview/assets")
            androidResources.noCompress += "gguf"
            require(file("src/reAlignedPreview/assets/ReAligned-Qwen3.5-0.8B-Q4_K.gguf").length() == 527502816L) {
                "Run scripts/prepare-local-ai.sh --realigned first."
            }
        }
        ndkVersion = "28.2.13676358"
        val llamaSource = layout.buildDirectory.dir("local-ai-inputs/llama.cpp-$llamaRevision").get().asFile
        require(llamaSource.resolve("include/llama.h").isFile) { "Run scripts/prepare-local-ai.sh first." }
        val model = rootProject.file("local_ai/src/main/assets/Qwen3.5-0.8B-Q4_0.gguf")
        require(!includeLocalAi || model.length() == 563036064L) { "The pinned model pack is missing. Run scripts/prepare-local-ai.sh." }
        defaultConfig.externalNativeBuild.cmake {
            abiFilters += if (reAlignedPreview) setOf("arm64-v8a") else setOf("arm64-v8a", "x86_64")
            arguments += listOf("-DENFOLD_LLAMA_SOURCE=${llamaSource.absolutePath}", "-DANDROID_STL=c++_static",
                "-DCMAKE_EXPORT_COMPILE_COMMANDS=ON", "-DCMAKE_BUILD_TYPE=Release")
            cppFlags += "-O3"
        }
        externalNativeBuild.cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    buildFeatures { compose = true; buildConfig = true }
}
androidComponents {
    beforeVariants(selector().withBuildType("preview")) { variant ->
        variant.enable = reAlignedPreview || speechPreview
    }
    beforeVariants(selector().withBuildType("release")) { variant ->
        if (reAlignedPreview || speechPreview) variant.enable = false
    }
}
ksp { arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path) }

dependencies {
    implementation(libs.opencc4j)
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation(libs.room.runtime)
    implementation(libs.sqlite.bundled)
    implementation(libs.coroutines)
    implementation(libs.mlkit.chinese)
    implementation(libs.tink.android)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.test.json)
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.window.manager)
    implementation(libs.androidx.window.core)
    implementation(libs.compose.material3)
}

// The migration test calls the same bundled SQLite native engine on the host JVM.
val migrationSqlite by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies { add(migrationSqlite.name, libs.sqlite.host) }
val hostOs = System.getProperty("os.name").lowercase()
val hostArm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
val sqliteHost = when {
    hostOs.startsWith("linux") -> if (hostArm) "linux_arm64" else "linux_x64"
    hostOs.startsWith("mac") && hostArm -> "osx_arm64"
    hostOs.startsWith("windows") && !hostArm -> "windows_x64"
    else -> null
}
val sqliteNatives = layout.buildDirectory.dir("migration-test-natives")
val unpackSqliteHost by tasks.registering(Sync::class) {
    from({ migrationSqlite.map { zipTree(it) } })
    include("natives/$sqliteHost/*")
    into(sqliteNatives)
}
tasks.withType<Test>().configureEach {
    dependsOn(unpackSqliteHost)
    systemProperty("java.library.path", sqliteNatives.get().dir("natives/$sqliteHost").asFile.absolutePath)
    systemProperty("enfold.schemas", layout.projectDirectory.dir("schemas").asFile.absolutePath)
}

abstract class PreparePrivacyAsset : DefaultTask() {
    @get:InputFile
    abstract val privacyFile: RegularFileProperty

    @get:InputFile
    abstract val privacyFileZhTw: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepare() {
        val directory = outputDirectory.get().asFile
        directory.mkdirs()
        privacyFile.get().asFile.copyTo(directory.resolve("privacy.md"), overwrite = true)
        privacyFileZhTw.get().asFile.copyTo(directory.resolve("privacy.zh-TW.md"), overwrite = true)
    }
}

val preparePrivacyAsset by tasks.registering(PreparePrivacyAsset::class) {
    privacyFile.set(rootProject.layout.projectDirectory.file("docs/play/privacy.md"))
    privacyFileZhTw.set(rootProject.layout.projectDirectory.file("docs/play/privacy.zh-TW.md"))
    outputDirectory.set(layout.buildDirectory.dir("generated/privacy-assets"))
}
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(preparePrivacyAsset, PreparePrivacyAsset::outputDirectory)
    }
}

// Both variants export the same Room schema file. Avoid simultaneous KSP writes/reads.
tasks.matching { it.name == "kspReleaseKotlin" }.configureEach {
    mustRunAfter("kspDebugKotlin")
}
