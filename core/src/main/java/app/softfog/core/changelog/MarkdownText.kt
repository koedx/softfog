package app.softfog.core.changelog

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.softfog.core.util.openLink

/** Inline Markdown as styled text; links open in another app (or are copied when none can). */
@Composable
fun rememberMarkdownLine(text: String): AnnotatedString {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    return remember(text, linkColor, codeBg) {
        buildAnnotatedString {
            for (s in Markdown.spans(text)) {
                val style = SpanStyle(
                    fontWeight = if (s.bold) FontWeight.SemiBold else null,
                    fontFamily = if (s.code) FontFamily.Monospace else null,
                    background = if (s.code) codeBg else Color.Unspecified,
                )
                val url = s.url
                if (url != null) {
                    val link = LinkAnnotation.Url(
                        url,
                        TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                    ) { openLink(context, url) { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
                    withLink(link) { withStyle(style) { append(s.text) } }
                } else withStyle(style) { append(s.text) }
            }
        }
    }
}

/** Markdown blocks (spec 04-changelog.md): headings, bullets and paragraphs, in the body text style. */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val blocks = remember(markdown) { Markdown.blocks(markdown) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        blocks.forEachIndexed { i, b ->
            MarkdownBlock(b, if (b is MdBlock.Heading && i > 0) Modifier.padding(top = 8.dp) else Modifier, style)
        }
    }
}

/** One block of [MarkdownText]. */
@Composable
internal fun MarkdownBlock(block: MdBlock, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    when (block) {
        is MdBlock.Heading -> Text(
            rememberMarkdownLine(block.text),
            style = if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            modifier = modifier,
        )
        is MdBlock.Bullet -> BulletLine(block.text, block.depth, style)
        is MdBlock.Paragraph -> Text(rememberMarkdownLine(block.text), modifier, style = style)
    }
}

/** One bullet item: "•" (or "◦" nested) in its own column so wrapped lines stay indented. */
@Composable
fun BulletLine(text: String, depth: Int = 0, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    Row(Modifier.padding(start = (depth * 16).dp)) {
        Text(if (depth == 0) "•" else "◦", style = style, modifier = Modifier.width(16.dp))
        Text(rememberMarkdownLine(text), style = style)
    }
}
