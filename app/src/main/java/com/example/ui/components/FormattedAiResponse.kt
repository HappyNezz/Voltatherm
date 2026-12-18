package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface AiBlock {
    data class Heading(val text: String) : AiBlock
    data class Bullet(val text: String) : AiBlock
    data class Numbered(val indexLabel: String, val text: String) : AiBlock
    data class Line(val text: String) : AiBlock
}

private val NUMBERED_LINE_REGEX = Regex("^(\\d+)[.)]\\s+(.+)$")
private val BULLET_LINE_REGEX = Regex("^[-*•]\\s+(.+)$")
private val HEADING_PREFIX_REGEX = Regex("^#{1,6}\\s*(.+)$")
private val BOLD_SEGMENT_REGEX = Regex("\\*\\*(.+?)\\*\\*")

@Composable
fun FormattedAiResponse(
    rawText: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(rawText) { parseAiResponseBlocks(rawText) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is AiBlock.Heading -> {
                    Text(
                        text = parseInlineMarkdown(block.text),
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 6.dp),
                    )
                }

                is AiBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = parseInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is AiBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.indexLabel}.",
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(22.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = parseInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is AiBlock.Line -> {
                    Text(
                        text = parseInlineMarkdown(block.text),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = textColor,
                    )
                }
            }
        }
    }
}

internal fun parseAiResponseBlocks(rawText: String): List<AiBlock> {
    val result = mutableListOf<AiBlock>()
    rawText.lines().forEach { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return@forEach
        if (trimmed == "---" || trimmed == "***") return@forEach

        val hashMatch = HEADING_PREFIX_REGEX.matchEntire(trimmed)
        if (hashMatch != null) {
            val clean = hashMatch.groupValues[1].trim().removeSuffix("**").removePrefix("**").trim()
            if (clean.isNotEmpty()) {
                result += AiBlock.Heading(clean)
            }
            return@forEach
        }

        val bulletMatch = BULLET_LINE_REGEX.matchEntire(trimmed)
        if (bulletMatch != null) {
            result += AiBlock.Bullet(bulletMatch.groupValues[1].trim())
            return@forEach
        }

        val numberedMatch = NUMBERED_LINE_REGEX.matchEntire(trimmed)
        if (numberedMatch != null) {
            result += AiBlock.Numbered(
                indexLabel = numberedMatch.groupValues[1],
                text = numberedMatch.groupValues[2].trim(),
            )
            return@forEach
        }

        val cleanNoStars = trimmed.replace("**", "").trim()
        val isSectionLabel = cleanNoStars.endsWith(":") &&
            cleanNoStars.length <= 44 &&
            cleanNoStars.count { it == ':' } == 1
        if (isSectionLabel) {
            result += AiBlock.Heading(cleanNoStars)
        } else {
            result += AiBlock.Line(trimmed)
        }
    }
    return result
}

private fun parseInlineMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in BOLD_SEGMENT_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first).replace("*", ""))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(match.groupValues[1].replace("*", ""))
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor).replace("*", ""))
        }
    }
}
