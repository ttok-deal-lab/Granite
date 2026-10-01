package com.estateslug.slug.crew.component

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** 숫자만 든 값을 "20,000"처럼 천 단위 쉼표로 보여 준다. 값 자체는 숫자만 둔다(참가비 입력) */
object ThousandsSeparatorTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.length <= 3) return TransformedText(text, OffsetMapping.Identity)
        val formatted = digits.reversed().chunked(3).joinToString(",").reversed()
        val length = digits.length
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var commas = 0
                for (index in 0 until offset.coerceAtMost(length)) {
                    if (index < length - 1 && (length - 1 - index) % 3 == 0) commas++
                }
                return offset + commas
            }

            override fun transformedToOriginal(offset: Int): Int =
                formatted.take(offset.coerceAtMost(formatted.length)).count { it != ',' }
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}
