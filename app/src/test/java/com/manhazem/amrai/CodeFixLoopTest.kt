package com.manhazem.amrai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeFixLoopTest {

    private val answer = "تمام:\n```bash\necho hi\n```"
    private val fixed = "صلّحت القوس الناقص.\n```bash\necho \"hi\"\n```"

    private class FakeRunner(
        private val outputs: List<TermuxOutput?>,
        private val available: Boolean = true
    ) : CommandRunner {
        var runs = 0
        override fun isAvailable() = available
        override fun runBlocking(block: CodeBlock, timeoutMs: Long): TermuxOutput? {
            val out = outputs[minOf(runs, outputs.size - 1)]
            runs++
            return out
        }
    }

    private class FakeResponder(private val reply: String) : Responder {
        var calls = 0
        var lastUserText: String? = null
        override fun respond(system: String, history: List<Msg>): Result<String> {
            calls++
            lastUserText = history.lastOrNull()?.text
            return Result.success(reply)
        }
    }

    @Test
    fun worksFirstTime() {
        val runner = FakeRunner(listOf(TermuxOutput("hi", "", 0)))
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(1, runner.runs)
        assertEquals(0, responder.calls)
        assertEquals(true, out.ranOk)
        assertTrue(out.note!!.contains("اشتغل"))
        assertEquals(answer, out.answer)
    }

    @Test
    fun failingRunIsFedBackAndTheFixedCodeWins() {
        val runner = FakeRunner(listOf(TermuxOutput("", "line 1: syntax error", 2), TermuxOutput("hi", "", 0)))
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(2, runner.runs)
        assertEquals(1, responder.calls)
        assertTrue(responder.lastUserText!!.contains("syntax error"))
        assertEquals(true, out.ranOk)
        assertTrue(out.answer.contains("echo \"hi\""))
    }

    @Test
    fun stopsAfterThreeAttemptsAndSaysItStillFails() {
        val runner = FakeRunner(listOf(TermuxOutput("", "boom", 1)))
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(CodeFixLoop.MAX_ATTEMPTS, runner.runs)
        assertEquals(false, out.ranOk)
        assertTrue(out.note!!.contains("لسه فيه خطأ"))
        assertTrue(out.note!!.contains("boom"))
    }

    @Test
    fun noTermuxMeansNoLoopAndNoClaims() {
        val runner = FakeRunner(listOf(TermuxOutput("hi", "", 0)), available = false)
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(0, runner.runs)
        assertNull(out.note)
        assertNull(out.ranOk)
    }

    @Test
    fun plainAnswersAreNotRun() {
        val runner = FakeRunner(listOf(TermuxOutput("", "", 0)))
        val out = CodeFixLoop(FakeResponder(fixed), runner, false).run("اكتبلي إعلان قصير")
        assertEquals(0, runner.runs)
        assertNull(out.ranOk)
    }

    @Test
    fun errorTextIsCappedBeforeItGoesToTheModel() {
        val big = "x".repeat(5000)
        val loop = CodeFixLoop(FakeResponder(fixed), FakeRunner(listOf(TermuxOutput("", big, 1))), true)
        val prompt = loop.fixPrompt(answer, big.take(CodeFixLoop.MAX_ERROR_CHARS))
        assertTrue(prompt.length < 5000 + 500)
    }

    @Test
    fun fileNameFollowsTheCodeNotTheOrder() {
        assertEquals("index.html", FileNames.forBlock(CodeBlock("html", "<h1>hi</h1>")))
        assertEquals("style.css", FileNames.forBlock(CodeBlock("css", "body { color: red }")))
        assertEquals("main.js", FileNames.forBlock(CodeBlock("js", "console.log(1)")))
        assertEquals("main.py", FileNames.forBlock(CodeBlock("python", "print(1)")))
        assertEquals("App.java", FileNames.forBlock(CodeBlock("java", "public class App { }")))
        assertEquals("data.json", FileNames.forBlock(CodeBlock("", "{\"a\": 1}")))
        val names = FileNames.forAnswer(
            listOf(CodeBlock("html", "<h1/>"), CodeBlock("css", "a{}"), CodeBlock("js", "x()"))
        )
        assertEquals(listOf("index.html", "style.css", "main.js"), names)
        assertFalse(names.contains("code1.txt"))
    }
}
