package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PolicyText() {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val blocks by produceState<Result<List<PolicyBlock>>?>(null, context, language) {
        value = withContext(Dispatchers.IO) {
            try {
                val name = if (language == "zh") "privacy.zh-TW.md" else "privacy.md"
                Result.success(context.assets.open(name).bufferedReader().use { parsePolicyMarkdown(it.readText()) })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
    }
    val palette = MaterialTheme.colorScheme
    val textBlocks = blocks?.getOrNull()
    when {
        blocks == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        textBlocks.isNullOrEmpty() -> Text(stringResource(R.string.operation_error))
        else -> SelectionContainer {
            Column(Modifier.widthIn(max = 660.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                textBlocks.forEach { block ->
                    val text = remember(block.text, palette.primary) {
                        buildAnnotatedString {
                            policySpans(block.text).forEach { span ->
                                when {
                                    span.url != null -> withLink(LinkAnnotation.Url(span.url,
                                        TextLinkStyles(style = SpanStyle(color = palette.primary,
                                            textDecoration = TextDecoration.Underline)))) { append(span.text) }
                                    span.bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) }
                                    else -> append(span.text)
                                }
                            }
                        }
                    }
                    when (block.kind) {
                        PolicyBlockKind.Heading -> Text(text,
                            Modifier.padding(top = EnfoldDesign.small).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                        PolicyBlockKind.Paragraph -> Text(text, style = MaterialTheme.typography.bodyLarge,
                            color = palette.onSurfaceVariant)
                        PolicyBlockKind.Bullet -> Row(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                            Text("•", color = palette.primary, style = MaterialTheme.typography.bodyLarge)
                            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                color = palette.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
