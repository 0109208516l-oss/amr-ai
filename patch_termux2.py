import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


P = 'app/src/main/java/com/manhazem/amrai/MainActivity.kt'

# imports
sub(P, '''import android.widget.EditText
import android.widget.ImageButton''',
    '''import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton''')

# state
sub(P, '''    private var localEngine: LocalEngine? = null''',
    '''    private var localEngine: LocalEngine? = null
    private val pendingRuns = HashSet<Int>()''')

# bubble: add the run button when the reply carries code
sub(P, '''        row.gravity = if (fromUser) Gravity.LEFT else Gravity.RIGHT
        box.addView(row)''',
    '''        if (output) {
            bubble.setBackgroundResource(R.drawable.bg_bubble_model)
            bubble.setTextColor(getColor(R.color.text_dim))
            bubble.typeface = android.graphics.Typeface.MONOSPACE
            bubble.textSize = 12.5f
        }
        row.gravity = if (fromUser) Gravity.LEFT else Gravity.RIGHT
        box.addView(row)

        if (!fromUser && !blocked && !output) {
            val block = CodeBlocks.first(text)
            if (block != null) addRunButton(block)
        }''')

sub(P, '''    private fun addBubble(text: String, fromUser: Boolean, blocked: Boolean) {''',
    '''    private fun addRunButton(block: CodeBlock) {
        val btn = Button(this)
        val runner = block.runner
        btn.text = if (runner == null) {
            getString(R.string.cannot_run, block.lang.ifBlank { "؟" })
        } else {
            getString(R.string.run_code)
        }
        btn.isAllCaps = false
        btn.textSize = 12.5f
        btn.setTextColor(getColor(if (runner == null) R.color.text_dim else R.color.accent_ink))
        btn.setBackgroundResource(if (runner == null) R.drawable.bg_item else R.drawable.bg_chip)
        btn.isEnabled = runner != null
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            (40 * resources.displayMetrics.density).toInt()
        )
        lp.topMargin = (2 * resources.displayMetrics.density).toInt()
        lp.gravity = Gravity.RIGHT
        btn.layoutParams = lp
        btn.setPadding(28, 0, 28, 0)
        if (runner != null) btn.setOnClickListener { runInTermux(block) }
        box.addView(btn)
    }

    private fun runInTermux(block: CodeBlock) {
        val runner = TermuxRunner(this)
        if (!runner.isInstalled()) {
            chat.add(Msg(runner.missingTermuxMessage(), false, false, true))
            render()
            return
        }
        val id = ((System.currentTimeMillis() / 1000) % 100000).toInt()
        pendingRuns.add(id)
        runner.run(id, block) { output ->
            ui.post {
                if (pendingRuns.remove(id)) {
                    val text = output ?: runner.notEnabledMessage()
                    chat.add(Msg(getString(R.string.run_output) + "\\n" + text, false, false, true))
                    render()
                }
            }
        }
        ui.postDelayed({
            if (pendingRuns.remove(id)) {
                TermuxResults.unregister(id)
                chat.add(Msg(getString(R.string.run_output) + "\\n" + runner.notEnabledMessage(), false, false, true))
                render()
            }
        }, 20000)
    }

    private fun addBubble(text: String, fromUser: Boolean, blocked: Boolean, output: Boolean = false) {''')

# render passes the output flag through
sub(P, '''            for (m in all) addBubble(m.text, m.fromUser, m.blocked)''',
    '''            for (m in all) addBubble(m.text, m.fromUser, m.blocked, m.output)''')

print("main activity wired for termux")
