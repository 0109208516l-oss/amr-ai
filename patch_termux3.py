import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


T = 'app/src/main/java/com/manhazem/amrai/TermuxRunner.kt'

# class implements CommandRunner
sub(T, 'class TermuxRunner(private val context: Context) {',
    'class TermuxRunner(private val context: Context) : CommandRunner {')

# blocking variant used by the fix loop
sub(T, '''    fun isInstalled(): Boolean = try {''',
    '''    override fun isAvailable(): Boolean = isInstalled()

    override fun runBlocking(block: CodeBlock, timeoutMs: Long): TermuxOutput? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var out: TermuxOutput? = null
        val id = ((System.currentTimeMillis() / 1000) % 100000).toInt()
        run(id, block) { result ->
            out = result
            latch.countDown()
        }
        latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        return out
    }

    fun isInstalled(): Boolean = try {''')

# run() now hands back the whole output
sub(T, '''    fun run(id: Int, block: CodeBlock, onResult: (String?) -> Unit) {
        val runner = block.runner
        if (runner == null) {
            onResult("مش عارف أشغّل لغة «${block.lang}». بشتغل bash و python3 بس.")
            return
        }
        if (!isInstalled()) {
            onResult(missingTermuxMessage())
            return
        }''',
    '''    fun run(id: Int, block: CodeBlock, onResult: (TermuxOutput?) -> Unit) {
        val runner = block.runner
        if (runner == null) {
            onResult(TermuxOutput("", "مش عارف أشغّل لغة «${block.lang}». بشتغل bash و python3 بس.", 1))
            return
        }
        if (!isInstalled()) {
            onResult(TermuxOutput("", missingTermuxMessage(), 1))
            return
        }''')

sub(T, '''        } catch (e: Exception) {
            TermuxResults.unregister(id)
            onResult(notEnabledMessage())
        }''',
    '''        } catch (e: Exception) {
            TermuxResults.unregister(id)
            onResult(TermuxOutput("", notEnabledMessage(), 1))
        }''')

# registry types
sub(T, '''object TermuxResults {
    private val listeners = HashMap<Int, (String?) -> Unit>()

    @Synchronized
    fun register(id: Int, f: (String?) -> Unit) {
        listeners[id] = f
    }''',
    '''object TermuxResults {
    private val listeners = HashMap<Int, (TermuxOutput?) -> Unit>()

    @Synchronized
    fun register(id: Int, f: (TermuxOutput?) -> Unit) {
        listeners[id] = f
    }''')

sub(T, '''    fun deliver(id: Int, text: String?) {''',
    '''    fun deliver(id: Int, text: TermuxOutput?) {''')

# receiver builds the structured output
sub(T, '''        val stdout = bundle.getString("stdout").orEmpty()
        val stderr = bundle.getString("stderr").orEmpty()
        val exit = bundle.getInt("exitCode", 0)
        val sb = StringBuilder()
        if (stdout.isNotBlank()) sb.append(stdout.trim())
        if (stderr.isNotBlank()) {
            if (sb.isNotEmpty()) sb.append("\\n\\n")
            sb.append(stderr.trim())
        }
        if (sb.isEmpty()) sb.append("(مفيش مخرجات، الكود خلص بكود $exit)")
        TermuxResults.deliver(id, sb.toString())''',
    '''        val stdout = bundle.getString("stdout").orEmpty()
        val stderr = bundle.getString("stderr").orEmpty()
        val exit = bundle.getInt("exitCode", 0)
        TermuxResults.deliver(id, TermuxOutput(stdout, stderr, exit))''')

print("termux runner refactored")
