import groovy.json.JsonSlurper
import java.nio.file.Files
import java.security.MessageDigest

plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}
val includeLocalAi = providers.gradleProperty("enfoldLocalAi").orNull == "true"
val reAlignedPreview = providers.gradleProperty("enfoldReAlignedTest").orNull == "true"
val includeSideloadAi = providers.gradleProperty("enfoldSideloadAi").orNull == "true"
val includePlayAi = providers.gradleProperty("enfoldPlayAi").orNull == "true"
val speechPreview = providers.gradleProperty("enfoldSpeechTest").orNull == "true"
val perfRevision = providers.gradleProperty("enfoldPerfRevision").orElse("local").get()
require(perfRevision == "local" || perfRevision.matches(Regex("[a-f0-9]{7,40}"))) {
    "Use a Git commit SHA for enfoldPerfRevision."
}
require(!(includeLocalAi && reAlignedPreview)) { "Use one optional AI profile at a time." }
require(!includePlayAi || (!includeLocalAi && !reAlignedPreview && !speechPreview)) {
    "Use the Play delivery profile separately from existing local and test profiles."
}
require(!includeSideloadAi || !(includePlayAi || includeLocalAi || reAlignedPreview || speechPreview)) {
    "Use the sideload model download profile on its own."
}
if (includePlayAi) {
    require(providers.gradleProperty("enfoldPlayDataSyncReviewed").orNull == "true") {
        "Review the Play delivery foreground-service permissions and declarations before enabling the profile."
    }
    require(providers.gradleProperty("enfoldLfmTermsReviewed").orNull == "true") {
        "Review Liquid AI redistribution conditions before enabling the Play delivery profile."
    }
    val entries = JsonSlurper().parse(rootProject.file("gradle/play-ai-inputs.json")) as List<*>
    for (raw in entries) {
        val entry = raw as Map<*, *>
        val assets = rootProject.file("${entry["pack"]}/src/main/assets")
        val payload = assets.resolve(entry["file"] as String)
        require(payload.isFile && !Files.isSymbolicLink(payload.toPath()) && payload.length() == (entry["bytes"] as Number).toLong()) {
            "Missing or wrong-sized Play input: ${entry["pack"]}/${entry["file"]}."
        }
        val digest = MessageDigest.getInstance("SHA-256")
        payload.inputStream().buffered().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        require(digest.digest().joinToString("") { "%02x".format(it) } == entry["sha256"]) {
            "SHA-256 does not match the pinned Play input for ${entry["pack"]}."
        }
        val legal = entry["legal"] as List<*>
        require(legal.all { name ->
            assets.resolve(name as String).let { file -> file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length() in 1..(1L shl 20) }
        }) { "Stage the required upstream legal files for ${entry["pack"]}." }
        val license = assets.resolve("LICENSE.txt").readBytes()
        require(MessageDigest.getInstance("SHA-256").digest(license).joinToString("") { "%02x".format(it) }
            == entry["licenseSha256"]) { "Wrong license text for ${entry["pack"]}." }
        val notice = assets.resolve("NOTICE.txt").readText()
        require(notice.contains(entry["source"] as String) && notice.contains(entry["revision"] as String)) {
            "NOTICE must include the pinned upstream source and revision for ${entry["pack"]}."
        }
        val allowed = setOf(entry["file"]) + legal
        require(assets.list()?.toSet() == allowed) { "Unexpected assets in ${entry["pack"]}." }
    }
}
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
        buildConfigField("boolean", "PLAY_AI_DELIVERY", includePlayAi.toString())
        buildConfigField("boolean", "SIDELOAD_AI_DELIVERY", includeSideloadAi.toString())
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
        // Validate standard Play optimization independently of the optional native model profiles.
        isMinifyEnabled = !includeLocalAi && !includePlayAi && !includeSideloadAi
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    buildTypes.create("preview") {
        initWith(buildTypes.getByName("release"))
        signingConfig = signingConfigs.getByName("debug")
        isDebuggable = false
        isMinifyEnabled = false
        matchingFallbacks += listOf("release")
    }
    if (speechPreview) {
        sourceSets.getByName("preview").assets.srcDir("src/speechPreview/assets")
        require(file("src/speechPreview/assets/vosk-model-small-cn-0.22.zip").length() == 43898754L) {
            "Run scripts/prepare-test-speech.sh first."
        }
    }
    if (includeSideloadAi) {
        val speech = file("src/speechPreview/assets/vosk-model-small-cn-0.22.zip")
        if (speech.exists()) {
            require(speech.isFile && !Files.isSymbolicLink(speech.toPath()) && speech.length() == 43_898_754L) {
                "Run scripts/prepare-test-speech.sh for the pinned Vosk archive."
            }
            val staged = speech.parentFile.walkTopDown().filter { it.isFile }
                .map { it.relativeTo(speech.parentFile).invariantSeparatorsPath }.toSet()
            require(staged == setOf(speech.name, "licenses/Vosk-model-Apache-2.0.txt")) {
                "The sideload speech assets must contain only the archive and its license."
            }
            val digest = MessageDigest.getInstance("SHA-256")
            speech.inputStream().use { input ->
                val bytes = ByteArray(128 * 1024)
                while (true) {
                    val count = input.read(bytes)
                    if (count < 0) break
                    digest.update(bytes, 0, count)
                }
            }
            require(digest.digest().joinToString("") { "%02x".format(it) } ==
                "3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba") {
                "The staged sideload speech archive does not match its pinned SHA-256."
            }
        }
        sourceSets.named("test") { kotlin.directories += "src/sideloadAiTest/java" }
        sourceSets.named("release") {
            manifest.srcFile("src/sideloadAi/AndroidManifest.xml")
            if (speech.isFile) assets.srcDir(speech.parentFile)
        }
    }
    sourceSets.named("main") {
        kotlin.directories += when {
            includePlayAi -> "src/playAi/java"
            includeSideloadAi -> "src/sideloadAi/java"
            else -> "src/offlineAi/java"
        }
    }
    if (includePlayAi) assetPacks += setOf(":play_lfm", ":play_granite", ":play_realigned", ":play_speech")
    if (includeLocalAi || reAlignedPreview || includePlayAi || includeSideloadAi) {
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
    beforeVariants(selector().withBuildType("debug")) { variant ->
        if (includePlayAi) variant.enable = false
    }
    beforeVariants(selector().withBuildType("preview")) { variant ->
        variant.enable = reAlignedPreview || speechPreview
    }
    beforeVariants(selector().withBuildType("release")) { variant ->
        if (reAlignedPreview || speechPreview) variant.enable = false
    }
}
ksp { arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path) }

dependencies {
    if (includePlayAi) implementation(libs.play.ai.delivery)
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
