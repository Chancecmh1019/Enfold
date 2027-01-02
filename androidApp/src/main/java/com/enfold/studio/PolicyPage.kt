package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class PolicySection(
    val title: String,
    val paragraphs: List<String>,
    val links: List<Pair<String, String>>,
)

private data class PolicyDocument(
    val title: String,
    val lead: String,
    val revision: String,
    val sections: List<PolicySection>,
)

/** The bundled document is the canonical website's JSON, not a separately edited translation. */
private fun parsePolicy(source: String, locale: String): PolicyDocument {
    val localized = JSONObject(source).getJSONObject(locale)
    val sections = localized.getJSONArray("sections")
    return PolicyDocument(
        localized.getString("title"), localized.getString("lead"), localized.getString("revised"),
        List(sections.length()) { index ->
            val section = sections.getJSONObject(index)
            val paragraphs = section.getJSONArray("paragraphs")
            val links = section.optJSONArray("links")
            PolicySection(
                section.getString("title"),
                List(paragraphs.length()) { paragraphs.getString(it) },
                links?.let { array ->
                    List(array.length()) { linkIndex ->
                        val pair = array.getJSONArray(linkIndex)
                        pair.getString(0) to pair.getString(1)
                    }
                }.orEmpty(),
            )
        },
    )
}

@Composable
internal fun PolicyText() {
    val context = LocalContext.current
    val locale = policyLocale(LocalConfiguration.current.locales[0].language)
    val uriHandler = LocalUriHandler.current
    var failedLink by remember(locale) { mutableStateOf(false) }
    val policy by produceState<Result<PolicyDocument>?>(null, context, locale) {
        value = withContext(Dispatchers.IO) {
            try {
                Result.success(context.assets.open("privacy.json").bufferedReader(Charsets.UTF_8).use {
                    parsePolicy(it.readText(), locale)
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
    }
    val palette = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val document = policy?.getOrNull()
    Column(Modifier.widthIn(max = 660.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
        when {
            policy == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            document == null -> Text(stringResource(R.string.operation_error), color = palette.error)
            else -> SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        Text(document.title, Modifier.semantics { heading() }, style = typography.headlineSmall)
                        Text(document.lead, style = typography.bodyLarge, color = palette.onSurfaceVariant)
                        Text(document.revision, style = typography.labelLarge, color = palette.onSurfaceVariant)
                    }
                    document.sections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                            Text(section.title, Modifier.semantics { heading() }, style = typography.titleLarge)
                            section.paragraphs.forEach { paragraph ->
                                Text(paragraph, style = typography.bodyLarge, color = palette.onSurfaceVariant)
                            }
                            section.links.forEach { (label, url) ->
                                val link = remember(label, url, palette.primary) {
                                    buildAnnotatedString {
                                        val https = policyHttpsUrl(url)
                                        if (https == null) append(label)
                                        else withLink(LinkAnnotation.Url(https, TextLinkStyles(style = SpanStyle(
                                            color = palette.primary, textDecoration = TextDecoration.Underline,
                                        )))) { append(label) }
                                    }
                                }
                                Text(link, Modifier.padding(top = EnfoldDesign.tiny), style = typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }

        // Use the browser only when requested. The policy itself is always read offline.
        EnfoldTextButton(onClick = {
            failedLink = try {
                uriHandler.openUri(policyWebsiteUrl(locale))
                false
            } catch (_: IllegalArgumentException) {
                true
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_policy_official_site)) }
        if (failedLink) Text(stringResource(R.string.operation_error), color = palette.error)
    }
}
