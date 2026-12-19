import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


P = 'app/src/main/java/com/manhazem/amrai/MainActivity.kt'

# a status line above the composer, so the loop can talk without filling the chat
sub('app/src/main/res/layout/activity_main.xml',
    '''    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal"
        android:gravity="center_vertical"
        android:padding="10dp"
        android:background="@color/surface">''',
    '''    <TextView
        android:id="@+id/status"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="@color/surface"
        android:gravity="center_vertical|start"
        android:paddingStart="18dp"
        android:paddingEnd="18dp"
        android:paddingTop="4dp"
        android:paddingBottom="4dp"
        android:textColor="@color/accent"
        android:textSize="12sp"
        android:visibility="gone" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal"
        android:gravity="center_vertical"
        android:padding="10dp"
        android:background="@color/surface">''')

sub(P, '''    private lateinit var subtitle: TextView''',
    '''    private lateinit var subtitle: TextView
    private lateinit var statusView: TextView''')

sub(P, '''        subtitle = findViewById(R.id.subtitle)''',
    '''        subtitle = findViewById(R.id.subtitle)
        statusView = findViewById(R.id.status)''')

sub(P, '''    private fun responder(): Responder {''',
    '''    private fun showStatus(text: String?) {
        if (text == null) {
            statusView.visibility = View.GONE
            statusView.text = ""
        } else {
            statusView.visibility = View.VISIBLE
            statusView.text = text
        }
    }

    private fun responder(): Responder {''')

# the answer path: run-and-fix when the phone can run it, self-review otherwise
sub(P, '''            val first = responder.respond(PromptBuilder.build(base, text, sections, local), history)
            first.mapCatching { answer ->
                val (finalText, note) = CodeReviewer.review(responder, answer, local)
                if (note != null) finalText + "\\n\\n— " + note else finalText
            }''',
    '''            val first = responder.respond(PromptBuilder.build(base, text, sections, local), history)
            first.mapCatching { answer ->
                val loop = CodeFixLoop(responder, TermuxRunner(this), local)
                val outcome = loop.run(answer) { s -> ui.post { showStatus(s) } }
                ui.post { showStatus(null) }
                if (outcome.note != null) {
                    outcome.answer + "\\n\\n— " + outcome.note
                } else {
                    val (reviewed, note) = CodeReviewer.review(responder, answer, local)
                    if (note != null) reviewed + "\\n\\n— " + note else reviewed
                }
            }''')

# manual run button now receives structured output
sub(P, '''        runner.run(id, block) { output ->
            ui.post {
                if (pendingRuns.remove(id)) {
                    val text = output ?: runner.notEnabledMessage()
                    chat.add(Msg(getString(R.string.run_output) + "\\n" + text, false, false, true))
                    render()
                }
            }
        }''',
    '''        runner.run(id, block) { output ->
            ui.post {
                if (pendingRuns.remove(id)) {
                    val text = when {
                        output == null -> runner.notEnabledMessage()
                        output.exitCode == 0 && output.stderr.isBlank() -> output.stdout.ifBlank { "(خلص من غير مخرجات)" }
                        else -> output.stdout.trim() + (if (output.stderr.isBlank()) "" else "\\n" + output.stderr.trim())
                    }
                    chat.add(Msg(getString(R.string.run_output) + "\\n" + text, false, false, true))
                    render()
                }
            }
        }''')

print("main wired to the fix loop")
