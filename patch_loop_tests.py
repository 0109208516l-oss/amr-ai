import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/CodeFixLoopTest.kt'
s = io.open(p, encoding='utf-8').read()

old = '''    @Test
    fun stopsAfterThreeAttemptsAndSaysItStillFails() {
        val runner = FakeRunner(listOf(TermuxOutput("", "boom", 1)))
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(CodeFixLoop.MAX_ATTEMPTS, runner.runs)
        assertEquals(false, out.ranOk)
        assertTrue(out.note!!.contains("لسه فيه خطأ"))
        assertTrue(out.note!!.contains("boom"))
    }'''

new = '''    @Test
    fun theSameErrorFiveTimesStopsAndNamesIt() {
        val runner = FakeRunner(listOf(TermuxOutput("", "line 4: syntax error", 1)))
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(CodeFixLoop.MAX_IDENTICAL_ERRORS, runner.runs)
        assertEquals(false, out.ranOk)
        assertTrue(out.note!!.contains("اتكرر"))
        assertTrue(out.note!!.contains("syntax error"))
    }

    @Test
    fun differentErrorsKeepRetryingUntilItRuns() {
        val outputs = ArrayList<TermuxOutput?>()
        for (i in 1..8) outputs.add(TermuxOutput("", "error number $i", 1))
        outputs.add(TermuxOutput("hi", "", 0))
        val runner = FakeRunner(outputs)
        val responder = FakeResponder(fixed)
        val out = CodeFixLoop(responder, runner, false).run(answer)
        assertEquals(9, runner.runs)
        assertEquals(true, out.ranOk)
        assertTrue(out.note!!.contains("اشتغل"))
    }

    @Test
    fun quotaErrorsStopTheLoopWithTheRightLine() {
        val runner = FakeRunner(listOf(TermuxOutput("", "boom", 1)))
        val quotaResponder = object : Responder {
            override fun respond(system: String, history: List<Msg>): Result<String> =
                Result.failure(Exception("المفتاح عليه ضغط دلوقتي. استنى دقيقة وجرّب تاني."))
        }
        val out = CodeFixLoop(quotaResponder, runner, false).run(answer)
        assertEquals(false, out.ranOk)
        assertTrue(out.note!!.contains("حصته"))
    }

    @Test
    fun lineNumbersDoNotMakeAnErrorLookNew() {
        assertEquals(
            CodeFixLoop.normalizeError("line 12: bad thing"),
            CodeFixLoop.normalizeError("Line 57:  bad thing")
        )
    }'''

assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('tests updated')
