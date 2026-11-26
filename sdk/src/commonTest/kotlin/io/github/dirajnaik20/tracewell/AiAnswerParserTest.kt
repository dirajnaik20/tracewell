package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.AiAnswerParser
import io.github.dirajnaik20.tracewell.core.AiResult
import kotlin.test.Test
import kotlin.test.assertEquals

class AiAnswerParserTest {
    @Test
    fun parsesThreeParts() {
        val text = """
            LIKELY CAUSE: The cart is still loading.
            WHERE TO LOOK:
            CartViewModel.kt:42  total()
            CartScreen.kt:88    LaunchedEffect
            SUGGESTED FIX: Start with an empty cart.
        """.trimIndent()
        assertEquals(
            AiResult.Answer(
                "The cart is still loading.",
                listOf("CartViewModel.kt:42  total()", "CartScreen.kt:88    LaunchedEffect"),
                "Start with an empty cart.",
            ),
            AiAnswerParser.parse(text),
        )
    }

    @Test
    fun parsesMarkdownHeadingsCaseInsensitively() {
        val answer = AiAnswerParser.parse(
            "## **Likely cause:** Still loading.\r\n" +
                "### Where to Look:\r\nCart.kt:42  total()\r\n" +
                "**suggested fix**: Start empty.",
        )
        assertEquals(AiResult.Answer("Still loading.", listOf("Cart.kt:42  total()"), "Start empty."), answer)
    }

    @Test
    fun fallsBackToTheWholeAnswerIfHeadingsAreMissing() {
        for (text in listOf("A plain answer", "LIKELY CAUSE: Only one heading")) {
            assertEquals(AiResult.Answer(text, emptyList(), ""), AiAnswerParser.parse(" \n$text\n "))
        }
    }

    @Test
    fun removesEmptyLocationLinesAndTrimsSections() {
        val text = "\nLIKELY CAUSE:  Still loading. \n\nWHERE TO LOOK:\n \n  \nSUGGESTED FIX:\n  Start empty.  \n\n"
        assertEquals(AiResult.Answer("Still loading.", emptyList(), "Start empty."), AiAnswerParser.parse(text))
    }
}
