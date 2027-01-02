package com.enfold.studio

import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.SettingsListGroup

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val apache = "dependency-licenses/Apache-2.0.txt"
private const val realignedAsset = "ReAligned-Qwen3.5-0.8B-Q4_K.gguf"
private const val speechAsset = "vosk-model-small-cn-0.22.zip"
private const val qwenAsset = "Qwen3.5-0.8B-Q4_0.gguf"

private data class LicenseEntry(
    val id: String,
    val name: String,
    @StringRes val group: Int,
    val kind: String? = null,
    @StringRes val kindLabel: Int = 0,
    val documents: List<String> = emptyList(),
    val website: String? = null,
    val modelAssets: Set<String> = emptySet(),
)

private val entries = listOf(
    LicenseEntry("noto", "Noto Serif", R.string.license_fonts, "SIL OFL 1.1",
        documents = listOf("font-licenses/NotoSerif-OFL.txt")),
    LicenseEntry("noto-tc", "Noto Serif TC", R.string.license_fonts, "SIL OFL 1.1",
        documents = listOf("font-licenses/NotoSerifTC-OFL.txt")),
    LicenseEntry("noto-jp-kr", "Noto Serif JP / KR", R.string.license_fonts, "SIL OFL 1.1",
        documents = listOf("font-licenses/NotoSerifJP-KR-OFL.txt")),
    LicenseEntry("compose", "Jetpack Compose / Compose Multiplatform", R.string.license_libraries, "Apache-2.0",
        documents = listOf(apache), website = "https://github.com/JetBrains/compose-multiplatform"),
    LicenseEntry("androidx", "AndroidX Activity, Room, SQLite and Window", R.string.license_libraries, "Apache-2.0",
        documents = listOf(apache), website = "https://github.com/androidx/androidx"),
    LicenseEntry("sqlite", "SQLite", R.string.license_libraries, kindLabel = R.string.license_public_domain,
        website = "https://www.sqlite.org/copyright.html"),
    LicenseEntry("coroutines", "Kotlin Coroutines", R.string.license_libraries, "Apache-2.0",
        documents = listOf(apache), website = "https://github.com/Kotlin/kotlinx.coroutines"),
    LicenseEntry("tink", "Tink", R.string.license_libraries, "Apache-2.0",
        documents = listOf("dependency-licenses/Tink-Apache-2.0.txt")),
    LicenseEntry("protobuf", "Protocol Buffers", R.string.license_libraries, "BSD-3-Clause",
        documents = listOf("dependency-licenses/Protobuf-BSD-3-Clause.txt")),
    LicenseEntry("opencc", "OpenCC and OpenCC4J", R.string.license_libraries, "Apache-2.0",
        documents = listOf("dependency-licenses/OpenCC-Apache-2.0.txt", "dependency-licenses/OpenCC4J-Apache-2.0.txt")),
    LicenseEntry("heaven", "Heaven / NLP Common", R.string.license_libraries, "Apache-2.0",
        documents = listOf("dependency-licenses/Heaven-Apache-2.0.txt", apache),
        website = "https://github.com/houbb/nlp-common"),
    LicenseEntry("vosk", "Vosk Android", R.string.license_libraries, "Apache-2.0",
        documents = listOf(apache), website = "https://github.com/alphacep/vosk-api"),
    LicenseEntry("jna", "Java Native Access", R.string.license_libraries, "Apache-2.0",
        documents = listOf(apache), website = "https://github.com/java-native-access/jna"),
    LicenseEntry("mlkit", "Google ML Kit", R.string.license_libraries, kindLabel = R.string.license_supplier_terms,
        website = "https://developers.google.com/ml-kit/terms"),
    LicenseEntry("llama", "llama.cpp", R.string.license_models, "MIT",
        documents = listOf("licenses/llama.cpp-MIT.txt"), modelAssets = setOf(realignedAsset, qwenAsset)),
    LicenseEntry("realigned", "ReAligned Qwen3.5", R.string.license_models, "Apache-2.0",
        documents = listOf(apache),
        website = "https://huggingface.co/Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF/tree/79c9a4ab055e2eebcd41b766f938c9dfe9890dcc",
        modelAssets = setOf(realignedAsset)),
    LicenseEntry("qwen", "Qwen3.5", R.string.license_models, "Apache-2.0",
        documents = listOf("licenses/Qwen3.5-0.8B-APACHE-2.0.txt"), modelAssets = setOf(qwenAsset)),
    LicenseEntry("lfm", "Liquid AI LFM2.5", R.string.license_models, "LFM Open License",
        documents = listOf("licenses/LFM-Open-License.txt"),
        website = "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/tree/8ed288026e23958ad9dfa92d53ed773a8eee7125",
        modelAssets = setOf("LFM2.5-1.2B-Instruct-Q4_K_M.gguf")),
    LicenseEntry("granite", "IBM Granite 4.0 H 1B", R.string.license_models, "Apache-2.0",
        documents = listOf(apache),
        website = "https://huggingface.co/ibm-granite/granite-4.0-h-1b-GGUF/tree/408580999f394d67b425c1e99ae9fe4a540c9672",
        modelAssets = setOf("granite-4.0-h-1b-Q4_K_M.gguf")),
    LicenseEntry("vosk-model", "Vosk Small Chinese 0.22", R.string.license_models, "Apache-2.0",
        documents = listOf(apache), website = "https://alphacephei.com/vosk/models", modelAssets = setOf(speechAsset)),
)

private fun Context.hasModelAsset(file: String): Boolean = try {
    assets.open(file).use { true }
} catch (_: IOException) { false }

@Composable
internal fun ThirdPartyLicenses(selectedId: String?, select: (String) -> Unit) {
    val context = LocalContext.current
    val bundled by produceState<Set<String>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            setOf(realignedAsset, speechAsset, qwenAsset).filterTo(mutableSetOf()) { context.hasModelAsset(it) }
        }
    }
    val packaged = bundled
    if (packaged == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val available = entries.filter { it.modelAssets.isEmpty() || it.modelAssets.any(packaged::contains) ||
        ((BuildConfig.SIDELOAD_AI_DELIVERY || BuildConfig.PLAY_AI_DELIVERY) &&
            it.id in setOf("llama", "realigned", "lfm", "granite")) }
    val selected = available.firstOrNull { it.id == selectedId }
    if (selected != null) {
        LicenseDocument(selected)
        return
    }
    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
        Text(stringResource(R.string.licenses_intro), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        available.groupBy { it.group }.forEach { (label, group) ->
            Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(stringResource(label), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
                SettingsListGroup(group.size) { index, shape ->
                    val entry = group[index]
                    SettingsDetailRow(entry.name, R.drawable.ic_editorial_document,
                        detail = entry.kind ?: stringResource(entry.kindLabel), shape = shape,
                        onClick = { select(entry.id) })
                }
            }
        }
    }
}

@Composable
private fun LicenseDocument(entry: LicenseEntry) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var failedLink by remember(entry.id) { mutableStateOf(false) }
    val contents by produceState<Result<List<String>>?>(null, context, entry.id) {
        value = withContext(Dispatchers.IO) {
            try {
                Result.success(entry.documents.map { path ->
                    context.assets.open(path).bufferedReader().use { it.readText() }
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IOException) {
                Result.failure(failure)
            }
        }
    }
    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
        Text(entry.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        Text(entry.kind ?: stringResource(entry.kindLabel), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        if (entry.kindLabel == R.string.license_supplier_terms) Text(stringResource(R.string.license_mlkit_explainer))
        if (entry.kindLabel == R.string.license_public_domain) Text(stringResource(R.string.license_sqlite_explainer))
        when {
            contents == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            contents?.isFailure == true -> Text(stringResource(R.string.license_text_unavailable),
                color = MaterialTheme.colorScheme.error)
            else -> SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                    contents?.getOrThrow().orEmpty().forEachIndexed { index, text ->
                        if (index > 0) HorizontalDivider()
                        text.trim().split(Regex("\\r?\\n[ \\t]*\\r?\\n")).forEach { block ->
                            Text(block, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        entry.website?.let { url ->
            EnfoldTextButton(onClick = {
                failedLink = try {
                    uriHandler.openUri(url)
                    false
                } catch (_: IllegalArgumentException) {
                    true
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.license_official_site)) }
        }
        if (failedLink) Text(stringResource(R.string.operation_error), color = MaterialTheme.colorScheme.error)
    }
}
