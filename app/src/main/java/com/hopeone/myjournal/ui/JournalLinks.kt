package com.hopeone.myjournal.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.hopeone.myjournal.R

internal data class JournalLink(val start: Int, val end: Int, val url: String)

private val urlStart = Regex("""(?<![\p{L}\p{N}_@./:-])(?:https?://|www\.)""", RegexOption.IGNORE_CASE)
private val urlBreak = """\s<>"'“”‘’「」『』《》〈〉，。！？、…""".let { Regex("[$it]") }
private val trailingPunctuation = ".,!?;:)]}"

internal fun journalLinks(body: String): List<JournalLink> {
    val links = mutableListOf<JournalLink>()
    var consumed = 0
    for (match in urlStart.findAll(body)) {
        val start = match.range.first
        if (start < consumed) continue
        val endOfPrefix = match.range.last + 1
        var end = urlBreak.find(body, endOfPrefix)?.range?.first ?: body.length
        val next = urlStart.findAll(body, endOfPrefix)
            .takeWhile { it.range.first < end }
            .firstOrNull { body[it.range.first - 1] in ",;|" }
        if (next != null) end = next.range.first - 1
        // 링크를 감싸는 괄호만 제거하고 URL 내부에서 짝이 맞는 괄호는 유지한다.
        val candidate = body.substring(start, end)
        val balance = mutableMapOf(
            ')' to candidate.count { it == '(' } - candidate.count { it == ')' },
            ']' to candidate.count { it == '[' } - candidate.count { it == ']' },
            '}' to candidate.count { it == '{' } - candidate.count { it == '}' },
        )
        while (end > endOfPrefix && body[end - 1] in trailingPunctuation) {
            val last = body[end - 1]
            val count = balance[last]
            if (count != null && count >= 0) break
            if (count != null) balance[last] = count + 1
            end--
        }
        if (end <= endOfPrefix) continue
        val raw = body.substring(start, end)
        val url = if (raw.startsWith("www.", ignoreCase = true)) "https://$raw"
        else raw.substringBefore(':').lowercase() + raw.substring(raw.indexOf(':'))
        val authority = url.substringAfter("://").takeWhile { it !in "/?#" }
        if (authority.isBlank() || authority.none { it.isLetterOrDigit() }) continue
        links += JournalLink(start, end, url)
        consumed = end
    }
    return links
}

@Composable
internal fun JournalLinkedBody(body: String) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.primary
    val annotated = remember(body, color, context) {
        buildAnnotatedString {
            append(body)
            for (link in journalLinks(body)) {
                addLink(
                    LinkAnnotation.Url(
                        link.url,
                        TextLinkStyles(style = SpanStyle(color = color, textDecoration = TextDecoration.Underline)),
                    ) {
                        // 일반 앱 링크 대신 Android의 기본 브라우저를 선택한다.
                        val browser = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
                        browser.action = Intent.ACTION_VIEW
                        browser.data = Uri.parse(link.url)
                        try {
                            context.startActivity(browser)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.browser_unavailable, Toast.LENGTH_SHORT).show()
                        }
                    },
                    link.start,
                    link.end,
                )
            }
        }
    }
    Text(annotated, style = MaterialTheme.typography.bodyLarge)
}
