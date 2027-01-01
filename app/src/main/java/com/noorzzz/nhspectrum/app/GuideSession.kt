package com.noorzzz.nhspectrum.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class GuideReply(val question: String, val guide: String?, val ai: String? = null)
internal data class GuideState(
    val installed: Boolean,
    val enabled: Boolean,
    val busy: Boolean = false,
    val info: String = "",
    val messages: List<GuideReply> = emptyList(),
    val draft: String = ""
)

/** Lives with the activity ViewModel. Only the model and opt-in are kept on disk. */
internal class GuideSession(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("guide_options",Context.MODE_PRIVATE)
    private val saved = LocalGuide.present(context)
    private val state = MutableStateFlow(GuideState(saved, saved && prefs.getBoolean("enabled",false)))
    val ui = state.asStateFlow()
    fun draft(text: String) = state.update { it.copy(draft = text.take(300)) }
    fun clear() { if (!state.value.busy) state.update { it.copy(messages=emptyList(),draft="",info="") } }
    fun enable(value: Boolean) {
        if (state.value.busy) return
        val enabled = value && LocalGuide.present(context)
        prefs.edit().putBoolean("enabled",enabled).apply()
        state.update { it.copy(enabled=enabled, info="") }
    }
    private fun run(label: String, block: suspend () -> String) {
        if (state.value.busy) return
        state.update { it.copy(busy=true,info=label) }
        scope.launch {
            val result = try { block() }
            catch (cancel: CancellationException) { throw cancel }
            catch (e: GuideProblem) { e.message.orEmpty() }
            catch (_: LinkageError) { "AI runtime unavailable for this Android build. Built-in answers still work." }
            catch (_: OutOfMemoryError) { "Not enough memory. Close other apps or choose a smaller model." }
            catch (_: java.io.IOException) { "File read or write failed. Check Downloads and free space." }
            catch (e: Exception) { "Local AI failed (${e.javaClass.simpleName}). Try the suggested text model. Built-in help is still available." }
            state.update { it.copy(info=result, busy=false, installed=LocalGuide.present(context)) }
        }
    }
    fun install(uri: Uri) = run("Checking the model file…") {
        LocalGuide.install(context,uri) { label -> state.update { it.copy(info=label) } }
        prefs.edit().putBoolean("enabled",true).apply()
        state.update { it.copy(enabled=true,installed=true) }
        "Test reply received · local AI enabled"
    }
    fun remove() = run("Removing model…") {
        if (!LocalGuide.remove(context)) throw GuideProblem("Could not delete the model.")
        prefs.edit().remove("enabled").apply()
        state.update { it.copy(enabled=false,installed=false) }
        "Model removed"
    }
    fun ask(raw: String, scans: String, ready: Boolean) {
        val question = raw.trim().take(300)
        if (question.isEmpty() || state.value.busy) return
        val previous = state.value.messages.lastOrNull()?.question
        val prompt = GuideAnswers.contextual(question, previous)
        val guide = GuideAnswers.builtIn(prompt,scans,ready)
        val reply = GuideReply(question, guide)
        state.update { it.copy(messages=(it.messages + reply).takeLast(20), draft="",info="") }
        if (guide == null && state.value.enabled && state.value.installed) run("Generating on this phone…") {
            val explanation = LocalGuide.explain(context, prompt, null)
            state.update { it.copy(messages=it.messages.dropLast(1) + reply.copy(ai=explanation)) }
            ""
        }
    }
}
