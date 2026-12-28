package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle

val LocalNumberFontFamily = staticCompositionLocalOf<FontFamily> { SpaceGroteskFontFamily }

private val NUMBER_RUN_REGEX = Regex("[0-9٠-٩]+(?:[.:][0-9٠-٩]+)*%?")

fun String.toStandardDigits(): String {
    if (isEmpty()) return this
    var changed = false
    for (ch in this) {
        if (ch in '٠'..'٩') {
            changed = true
            break
        }
    }
    if (!changed) return this
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '٠'..'٩') {
            sb.append(('0'.code + (ch - '٠')).toChar())
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun formatDigits(text: String): String = text.toStandardDigits()

fun formatDigits(number: Int): String = number.toString()

fun buildMixedNumberText(
    rawText: String,
    numberFont: FontFamily = SpaceGroteskFontFamily
): AnnotatedString {
    val normalized = rawText.toStandardDigits()
    return buildAnnotatedString {
        var lastIndex = 0
        for (match in NUMBER_RUN_REGEX.findAll(normalized)) {
            if (match.range.first > lastIndex) {
                append(normalized.substring(lastIndex, match.range.first))
            }
            withStyle(
                SpanStyle(
                    fontFamily = numberFont,
                    fontFeatureSettings = "tnum"
                )
            ) {
                append(match.value)
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < normalized.length) {
            append(normalized.substring(lastIndex))
        }
    }
}

@Composable
fun styledNumberText(rawText: String): AnnotatedString {
    val numberFont = LocalNumberFontFamily.current
    return remember(rawText, numberFont) {
        buildMixedNumberText(rawText, numberFont)
    }
}
