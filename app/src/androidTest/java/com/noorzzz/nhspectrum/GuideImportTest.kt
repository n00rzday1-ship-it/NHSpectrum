package com.noorzzz.nhspectrum

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.noorzzz.nhspectrum.app.GuideFile
import com.noorzzz.nhspectrum.app.GuideProblem
import com.noorzzz.nhspectrum.app.GuideSession
import com.noorzzz.nhspectrum.app.LocalGuide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class GuideImportTest {
    @Test fun importAndCheckSavedModel() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = File(context.filesDir, "model-test.bin")
        val real = InstrumentationRegistry.getArguments().getString("fieldModel") == "true"
        if (real) {
            assertFalse(LocalGuide.present(context))
            assertTrue(fixture.isFile)
            LocalGuide.installStream(context, GuideFile.QWEN, {}) { fixture.inputStream() }
            assertTrue(LocalGuide.present(context))
            val initial = GuideSession(context,this)
            initial.enable(true)
            val restored = GuideSession(context,this)
            assertTrue(restored.ui.value.enabled)
            restored.ask("what is blutooth and who created this?", "Private status", false)
            restored.ask("full form wifi", "Private status", false)
            assertFalse(restored.ui.value.busy)
            assertTrue(restored.ui.value.messages.first().guide.orEmpty().contains("Ericsson"))
            assertTrue(restored.ui.value.messages.last().guide.orEmpty().contains("no official full form"))
            assertTrue(restored.ui.value.messages.all { it.ai == null })
            restored.enable(false)
            assertFalse(GuideSession(context,this).ui.value.enabled)
        }
        val before = LocalGuide.present(context)
        try {
            LocalGuide.installStream(context, "download.litertlm", {}) {
                "Access to model is restricted".byteInputStream()
            }
            fail("A downloaded error page should be rejected")
        } catch (e: GuideProblem) { assertTrue(e.message!!.contains("access error")) }
        assertEquals(before, LocalGuide.present(context))
        if (real) {
            val reply = LocalGuide.explain(context, "What is two plus two? Answer in one digit.", null)
            assertTrue("Expected a short answer for 2 + 2, got ${reply.take(120)}",
                reply.contains('4') || reply.contains("four", true))
            assertTrue(LocalGuide.remove(context))
            assertFalse(LocalGuide.present(context))
        }
    }
}
