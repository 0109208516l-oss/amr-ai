import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# strings
sub('app/src/main/res/values/strings.xml',
    '''    <string name="run_code">شغّل الكود في Termux</string>''',
    '''    <string name="run_code">شغّل في Termux</string>
    <string name="copy_code">انسخ</string>
    <string name="save_file">احفظ</string>
    <string name="save_project">احفظ المشروع zip</string>
    <string name="copied">اتنسخ</string>
    <string name="saved_ok">اتحفظ في Downloads/AMR Ai: %1$s</string>
    <string name="save_failed">مش قادر أحفظ: %1$s</string>''')

# legacy write permission for Android 9 and below
sub('app/src/main/AndroidManifest.xml',
    '''    <uses-permission android:name="com.termux.permission.RUN_COMMAND" />''',
    '''    <uses-permission android:name="com.termux.permission.RUN_COMMAND" />
    <uses-permission
        android:name="android.permission.WRITE_EXTERNAL_STORAGE"
        android:maxSdkVersion="28" />''')

P = 'app/src/main/java/com/manhazem/amrai/MainActivity.kt'

# imports
sub(P, '''import android.content.Intent
import android.os.Bundle''',
    '''import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle''')

# swap the single run button for a full action row
sub(P, '''        if (!fromUser && !blocked && !output) {
            val block = CodeBlocks.first(text)
            if (block != null) addRunButton(block)
        }''',
    '''        if (!fromUser && !blocked && !output) {
            val blocks = CodeBlocks.extract(text)
            if (blocks.isNotEmpty()) addCodeActions(blocks)
        }''')

old_btn = '''    private fun addRunButton(block: CodeBlock) {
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
    }'''

new_btn = '''    private fun actionButton(label: String, accent: Boolean, onClick: () -> Unit): Button {
        val btn = Button(this)
        btn.text = label
        btn.isAllCaps = false
        btn.textSize = 12f
        btn.setTextColor(getColor(if (accent) R.color.accent_ink else R.color.text_dim))
        btn.setBackgroundResource(if (accent) R.drawable.bg_chip else R.drawable.bg_item)
        val density = resources.displayMetrics.density
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            (40 * density).toInt()
        )
        lp.topMargin = (2 * density).toInt()
        lp.marginStart = (6 * density).toInt()
        btn.layoutParams = lp
        btn.setPadding(22, 0, 22, 0)
        btn.setOnClickListener { onClick() }
        return btn
    }

    private fun addCodeActions(blocks: List<CodeBlock>) {
        val names = FileNames.forAnswer(blocks)
        blocks.forEachIndexed { index, block ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.layoutDirection = View.LAYOUT_DIRECTION_RTL
            if (block.runner != null) {
                row.addView(actionButton(getString(R.string.run_code), true) { runInTermux(block) })
            } else if (blocks.size == 1) {
                row.addView(
                    actionButton(getString(R.string.cannot_run, block.lang.ifBlank { "؟" }), false) {}
                )
            }
            row.addView(actionButton(getString(R.string.copy_code), false) { copyCode(block.code) })
            row.addView(actionButton(getString(R.string.save_file) + " " + names[index], false) {
                saveBlock(names[index], block.code)
            })
            box.addView(row)
        }
        if (blocks.size >= 2) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.addView(actionButton(getString(R.string.save_project), true) { saveProject(blocks, names) })
            box.addView(row)
        }
    }

    private fun copyCode(code: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("AMR Ai", code))
        toast(getString(R.string.copied))
    }

    private fun saveBlock(name: String, code: String) {
        val result = FileSaver(this).saveText(name, code)
        result.fold(
            onSuccess = { chat.add(Msg(getString(R.string.saved_ok, name), false, false, true)); render() },
            onFailure = { toast(getString(R.string.save_failed, it.message ?: "")) }
        )
    }

    private fun saveProject(blocks: List<CodeBlock>, names: List<String>) {
        val files = blocks.mapIndexed { i, b -> names[i] to b.code }
        val result = FileSaver(this).saveZip("amr-ai-project.zip", files)
        result.fold(
            onSuccess = {
                chat.add(
                    Msg(getString(R.string.saved_ok, "amr-ai-project.zip (" + names.joinToString(", ") + ")"), false, false, true)
                )
                render()
            },
            onFailure = { toast(getString(R.string.save_failed, it.message ?: "")) }
        )
    }

    private fun toast(text: String) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()
    }'''

sub(P, old_btn, new_btn)

print("code actions wired")
