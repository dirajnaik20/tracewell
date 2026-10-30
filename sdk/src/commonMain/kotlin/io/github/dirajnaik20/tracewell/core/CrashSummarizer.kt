package io.github.dirajnaik20.tracewell.core

/** Plain-language crash summary. Works offline, with no AI. */
data class CrashSummary(
    val headline: String,
    val whatHappened: String,
    val matchedRule: Boolean,
)

object CrashSummarizer {
    private class Rule(val match: String, val explain: (CrashRecord) -> String)

    private val rules = listOf(
        Rule("NullPointerException") {
            "Your app tried to use something that was empty. ${it.locationHint()}"
        },
        Rule("Unexpectedly found nil") {
            "Your app tried to use a value that was nil. ${it.locationHint()}"
        },
        Rule("IndexOutOfBoundsException") {
            "Your app asked for an item at a position that doesn't exist in the list. ${it.locationHint()}"
        },
        Rule("Index out of range") {
            "Your app asked for an item at a position that doesn't exist in the array. ${it.locationHint()}"
        },
        Rule("NetworkOnMainThreadException") {
            "Your app made a network call on the main thread, which freezes the screen. Move it to a background thread."
        },
        Rule("SQLiteConstraintException") {
            "A database write broke a rule, such as a missing required value or a duplicate unique value. ${it.locationHint()}"
        },
        Rule("NSInvalidArgumentException") {
            "An Apple framework was handed a value it can't accept. ${it.locationHint()}"
        },
    )

    fun summarize(crash: CrashRecord): CrashSummary {
        val haystack = crash.exceptionType + " " + (crash.message ?: "")
        val rule = rules.firstOrNull { haystack.contains(it.match, ignoreCase = true) }
        val short = crash.exceptionType.substringAfterLast('.')
        return if (rule != null) {
            CrashSummary(headline = short, whatHappened = rule.explain(crash), matchedRule = true)
        } else {
            CrashSummary(
                headline = short,
                whatHappened = "The app stopped because of $short. The full stack trace is below.",
                matchedRule = false,
            )
        }
    }

    private fun CrashRecord.locationHint(): String = "It happened at $location."
}
