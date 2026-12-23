package com.noorzzz.nhspectrum.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** No network fallback, scanner commands, chat log or access to raw observations. */
object LocalGuide {
    private const val MAX_BYTES = 3L * 1024 * 1024 * 1024
    private val lock = Mutex()
    private fun model(context: Context) = File(context.noBackupFilesDir, "guide.litertlm")
    fun present(context: Context) = model(context).isFile

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock { model(context).delete() }
    }

    suspend fun install(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            val resolver = context.contentResolver
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            require(name?.endsWith(".litertlm", ignoreCase = true) == true) { "Choose a .litertlm text model" }
            val destination = model(context)
            val temporary = File.createTempFile("guide-", ".partial", context.noBackupFilesDir)
            try {
                val max = minOf(MAX_BYTES, temporary.usableSpace - 256L * 1024 * 1024)
                var size = 0L
                requireNotNull(resolver.openInputStream(uri)).use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            require(size <= max) { "Model exceeds 3 GiB or available storage" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                require(size > 0) { "Empty model file" }
                ensureActive()
                check(temporary.renameTo(destination)) { "Could not store model" }
            } finally { temporary.delete() }
        }
    }

    suspend fun explain(context: Context, question: String, reference: String) = withContext(Dispatchers.Default) {
        lock.withLock {
            val path = model(context)
            check(path.isFile)
            val config = EngineConfig(modelPath = path.absolutePath)
            Engine(config).use { engine ->
                engine.initialize()
                ensureActive()
                val conversation = ConversationConfig(systemInstruction = Contents.of(
                    "Explain only NHSpectrum readings, limitations and defensive troubleshooting in plain language. " +
                        "Use the supplied reference. Do not invent data, infer locations, or recommend device targeting or firmware operations. " +
                        "For unrelated topics say you cannot answer. Use at most four sentences."
                ))
                engine.createConversation(conversation).use { chat ->
                    chat.sendMessage("Reference\n$reference\nQuestion\n$question").toString().trim()
                        .take(1800).ifEmpty { error("Empty response") }
                }
            }
        }
    }
}
