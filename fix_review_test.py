import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/CodeReviewTest.kt'
s = io.open(p, encoding='utf-8').read()
a = """    private class Seq(vararg val replies: Result<String>) : Responder {
        var calls = 0
        var lastSystem: String? = null
        override fun respond(system: String, history: List<Msg>): Result<String> {
            lastSystem = system
            val r = replies[minOf(calls, replies.size - 1)]
            calls++
            return r
        }
    }"""
b = """    private class Seq(private val replies: List<Result<String>>) : Responder {
        var calls = 0
        var lastSystem: String? = null
        override fun respond(system: String, history: List<Msg>): Result<String> {
            lastSystem = system
            val r = replies[minOf(calls, replies.size - 1)]
            calls++
            return r
        }
    }"""
assert a in s
s = s.replace(a, b, 1)
s = s.replace('Seq(Result.success("اتنفذ."))', 'Seq(listOf(Result.success("اتنفذ.")))')
s = s.replace('Seq(Result.success(reviewed))', 'Seq(listOf(Result.success(reviewed)))')
s = s.replace('Seq(Result.success("مش عارف أراجع الكود ده."))', 'Seq(listOf(Result.success("مش عارف أراجع الكود ده.")))')
s = s.replace('Seq(Result.failure(Exception("boom")))', 'Seq(listOf(Result.failure(Exception("boom"))))')
io.open(p, 'w', encoding='utf-8').write(s)
print('ok')
