package io.github.dirajnaik20.tracewell

import io.github.dirajnaik20.tracewell.core.AiExplainer
import io.github.dirajnaik20.tracewell.core.AiFailure
import io.github.dirajnaik20.tracewell.core.AiResult
import io.github.dirajnaik20.tracewell.core.CrashRecord
import io.github.dirajnaik20.tracewell.core.LogEvent
import io.github.dirajnaik20.tracewell.core.LogLevel
import io.github.dirajnaik20.tracewell.engine.CrashStore
import io.github.dirajnaik20.tracewell.engine.ExplainState
import io.github.dirajnaik20.tracewell.engine.LogSource
import io.github.dirajnaik20.tracewell.engine.LogViewModel
import io.github.dirajnaik20.tracewell.engine.explanationKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class LogViewModelExplainTest {
    private val crash = CrashRecord(100, "NullPointerException", null, "Cart.kt:42", listOf("at Cart.total(Cart.kt:42)"))
    private val line = LogEvent(75, LogLevel.Error, "Cart", "Could not load cart")
    private val answer = AiResult.Answer("Cart is null", listOf("Cart.kt:42  total"), "Start with an empty cart")

    @Test
    fun anAnswerMovesFromIdleThroughThinkingToDoneAndIsCachedUntilAskedAgain() = runBlocking {
        val explainer = FakeExplainer()
        withModel(explainer) { model, _ ->
            val key = line.explanationKey()
            assertEquals(ExplainState.Idle, model.explanations.value[key] ?: ExplainState.Idle)
            model.explainLine(line)
            assertEquals(ExplainState.Thinking, model.explanations.value[key])
            assertTrue(explainer.prompts.receive().contains(line.message))

            model.explainLine(line)
            model.explainAgain(key)
            explainer.results.send(answer)
            val result = model.explanations.first { it[key] is ExplainState.Done }[key]
            assertEquals(answer, assertIs<ExplainState.Done>(result).answer)

            model.explainLine(line)
            assertEquals(result, model.explanations.value[key])
            assertTrue(explainer.prompts.tryReceive().isFailure)

            model.explainAgain(key)
            assertEquals(ExplainState.Thinking, model.explanations.value[key])
            assertTrue(explainer.prompts.receive().contains(line.message))
            val nextAnswer = answer.copy(suggestedFix = "Wait until the cart loads")
            explainer.results.send(nextAnswer)
            val next = model.explanations.first { it[key] is ExplainState.Done }[key]
            assertEquals(nextAnswer, assertIs<ExplainState.Done>(next).answer)
        }
    }

    @Test
    fun cancellingReturnsToIdleAndCancelsTheExplainer() = runBlocking {
        val explainer = FakeExplainer()
        withModel(explainer) { model, _ ->
            val key = line.explanationKey()
            model.explainLine(line)
            explainer.prompts.receive()
            model.cancelExplain(key)
            assertEquals(ExplainState.Idle, model.explanations.value[key])
            explainer.finished.receive()
            assertEquals(ExplainState.Idle, model.explanations.value[key])
        }
    }

    @Test
    fun aMissingExplainerOrKeyGivesNotConfiguredImmediately() = runBlocking {
        val unconfigured = FakeExplainer(modelLabel = null)
        for (explainer in listOf(null, unconfigured)) {
            withModel(explainer) { model, _ ->
                model.explainLine(line)
                assertEquals(ExplainState.Failed(AiFailure.NotConfigured), model.explanations.value[line.explanationKey()])
            }
        }
        assertTrue(unconfigured.prompts.tryReceive().isFailure)
    }

    @Test
    fun savingAKeyUpdatesTheLabelAndClearsTheAddAKeyMessage() = runBlocking {
        val explainer = FakeExplainer(modelLabel = null)
        withModel(explainer) { model, _ ->
            val key = line.explanationKey()
            model.explainLine(line)
            assertEquals(ExplainState.Failed(AiFailure.NotConfigured), model.explanations.value[key])
            assertNull(model.modelLabel.value)

            model.saveAiKey("  gsk_test  ")
            assertEquals("gsk_test", explainer.savedKey)
            assertEquals("Fake model", model.modelLabel.value)
            assertFalse(key in model.explanations.value)

            model.saveAiKey("   ")
            assertNull(explainer.savedKey)
            assertNull(model.modelLabel.value)
        }
    }

    @Test
    fun dismissingTheCrashClearsItsExplanationAndCancelsTheRequest() = runBlocking {
        val explainer = FakeExplainer()
        withModel(explainer) { model, store ->
            val key = crash.explanationKey()
            model.crash.first { it == crash }
            model.explainCrash()
            explainer.prompts.receive()
            assertEquals(ExplainState.Thinking, model.explanations.value[key])

            model.dismissCrash()
            assertNull(model.crash.value)
            assertFalse(key in model.explanations.value)
            explainer.finished.receive()
            store.cleared.receive()
            assertFalse(key in model.explanations.value)
        }
    }

    @Test
    fun promptsUseTheLastFiftyCapturedLinesBeforeTheSelectedEvent() = runBlocking {
        val explainer = FakeExplainer()
        val before = (1L..70).map { LogEvent(it, LogLevel.Info, "Cart", "entry $it.") }
        val sameTimeBefore = line.copy(message = "same time before")
        val sameTimeAfter = line.copy(message = "same time after")
        val afterCrash = line.copy(timeMillis = 110, message = "after crash")
        withModel(explainer, before + listOf(sameTimeBefore, line, sameTimeAfter, afterCrash)) { model, _ ->
            model.capture()
            model.crash.first { it == crash }

            model.explainLine(line)
            val linePrompt = explainer.prompts.receive()
            assertTrue("entry 22." in linePrompt)
            assertFalse("entry 21." in linePrompt)
            assertTrue("same time before" in linePrompt)
            assertFalse("same time after" in linePrompt)
            model.cancelExplain(line.explanationKey())

            model.explainCrash()
            val crashPrompt = explainer.prompts.receive()
            assertTrue("entry 24." in crashPrompt)
            assertFalse("entry 23." in crashPrompt)
            assertTrue("same time after" in crashPrompt)
            assertFalse("after crash" in crashPrompt)
            model.cancelExplain(crash.explanationKey())
        }
    }

    private suspend fun withModel(
        explainer: AiExplainer?,
        events: List<LogEvent> = emptyList(),
        test: suspend (LogViewModel, FakeCrashStore) -> Unit,
    ) = withTimeout(5_000) {
        val source = object : LogSource {
            override fun events(sinceMillis: Long) = events.asFlow()
        }
        val store = FakeCrashStore(crash)
        test(LogViewModel(source, store, explainer, scope = this), store)
    }

    private class FakeCrashStore(private val crash: CrashRecord) : CrashStore {
        val cleared = Channel<Unit>(Channel.UNLIMITED)
        override fun last(): CrashRecord = crash
        override fun clear() { cleared.trySend(Unit) }
    }

    private class FakeExplainer(override var modelLabel: String? = "Fake model") : AiExplainer {
        var savedKey: String? = null
        val prompts = Channel<String>(Channel.UNLIMITED)

        override fun saveKey(key: String?) {
            savedKey = key
            modelLabel = key?.let { "Fake model" }
        }
        val results = Channel<AiResult>(Channel.UNLIMITED)
        val finished = Channel<Unit>(Channel.UNLIMITED)

        override suspend fun explain(prompt: String): AiResult {
            prompts.send(prompt)
            return try {
                results.receive()
            } finally {
                finished.trySend(Unit)
            }
        }
    }
}
