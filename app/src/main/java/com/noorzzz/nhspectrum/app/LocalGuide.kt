package com.noorzzz.nhspectrum.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

/** Serialise model replacement and inference. Neither operation needs the network. */
object LocalGuide {
    private const val MAX_BYTES = 3L * 1024 * 1024 * 1024
    private val lock = Mutex()
    private fun model(context: Context) = File(context.noBackupFilesDir, "guide.litertlm")
    fun present(context: Context) = model(context).isFile
    fun modelMb(context: Context) = model(context).length() / 1_000_000L
    private fun cache(context: Context) = File(context.cacheDir,"local-guide")

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            cache(context).deleteRecursively()
            !present(context) || model(context).delete()
        }
    }

    private fun validate(path: File) {
        val prefix = ByteArray(256)
        path.inputStream().use { it.read(prefix) }
        GuideFile.checkHeader(prefix, path.length())
    }

    suspend fun install(context: Context, uri: Uri, stage: (String) -> Unit) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty()
        installStream(context, name, stage) {
            resolver.openInputStream(uri) ?: throw GuideProblem("Cannot open the selected file.")
        }
    }

    internal suspend fun installStream(context: Context, name: String, stage: (String) -> Unit,
        open: () -> java.io.InputStream) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!name.endsWith(".litertlm", true)) throw GuideProblem("Choose a .litertlm file. Check the download if your browser showed an access error.")
            val destination = model(context)
            val temporary = File.createTempFile("candidate-", ".litertlm", context.noBackupFilesDir)
            try {
                val max = minOf(MAX_BYTES, temporary.usableSpace - 256L * 1024 * 1024)
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                open().use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            if (size > max) throw GuideProblem("Free more storage or choose a model under 3 GiB.")
                            digest.update(buffer,0,count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                validate(temporary)
                if (name == GuideFile.QWEN && digest.digest().joinToString("") { "%02x".format(it) } != GuideFile.DIGEST)
                    throw GuideProblem("The Qwen download differs from the verified file. Check the download and version.")
                stage("Testing a short reply on your phone…")
                // Probe before committing so a rejected import cannot destroy a working model.
                val scratch = File(cache(context),"probe")
                try {
                    generate(temporary, scratch, "Please reply with only the word OK.")
                } finally { scratch.deleteRecursively() }
                ensureActive()
                if (!temporary.renameTo(destination)) throw GuideProblem("Could not save the tested model.")
                cache(context).deleteRecursively()
            } finally { temporary.delete() }
        }
    }

    private fun generate(path: File, directory: File, prompt: String): String {
        if (!android.os.Process.is64Bit()) throw GuideProblem("Local AI needs a 64-bit Android installation.")
        directory.mkdirs()
        val config = EngineConfig(modelPath = path.absolutePath, cacheDir = directory.absolutePath)
        return Engine(config).use { engine ->
            engine.initialize()
            // Use one user turn. Some small model templates reject the system role.
            engine.createConversation().use { chat ->
                val raw = chat.sendMessage(prompt).toString()
                val clean = raw.substringAfterLast("</think>").substringBefore("<think>").trim()
                if (clean.isBlank()) throw GuideProblem("No text returned. Try a non-thinking text model.")
                clean.take(1800)
            }
        }
    }

    suspend fun explain(context: Context, question: String, reference: String?) = withContext(Dispatchers.Default) {
        lock.withLock {
            val path = model(context)
            if (!path.isFile) throw GuideProblem("Choose a local text model first.")
            validate(path)
            val prompt = buildString {
                appendLine("Answer the question briefly in plain language. Say if unsure. You cannot access or operate devices or determine their locations.")
                reference?.let { appendLine("NHSpectrum guide: $it") }
                append("Question: $question")
            }
            generate(path, File(cache(context),"active"), prompt)
        }
    }
}
