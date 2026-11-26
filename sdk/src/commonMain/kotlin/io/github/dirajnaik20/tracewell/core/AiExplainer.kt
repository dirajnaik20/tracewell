package io.github.dirajnaik20.tracewell.core

interface AiExplainer {
    /** Null when no key is configured. */
    val modelLabel: String?

    suspend fun explain(prompt: String): AiResult
}

sealed interface AiResult {
    data class Answer(
        val likelyCause: String,
        val whereToLook: List<String>,
        val suggestedFix: String,
    ) : AiResult

    data class Failed(val reason: AiFailure, val detail: String? = null) : AiResult
}

enum class AiFailure { NotConfigured, NoNetwork, KeyRefused, Busy, Other }
