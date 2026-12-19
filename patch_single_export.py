import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


P = 'app/src/main/java/com/manhazem/amrai/MainActivity.kt'

old = '''    private fun addCodeActions(blocks: List<CodeBlock>) {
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
    }'''

new = '''    private fun addCodeActions(blocks: List<CodeBlock>) {
        val names = FileNames.forAnswer(blocks)
        val single = blocks.size == 1

        blocks.forEachIndexed { index, block ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.layoutDirection = View.LAYOUT_DIRECTION_RTL
            if (block.runner != null) {
                row.addView(actionButton(getString(R.string.run_code), true) { runInTermux(block) })
            } else if (single) {
                row.addView(
                    actionButton(getString(R.string.cannot_run, block.lang.ifBlank { "؟" }), false) {}
                )
            }
            row.addView(actionButton(getString(R.string.copy_code), false) { copyCode(block.code) })
            if (single) {
                row.addView(actionButton(getString(R.string.save_file) + " " + names[index], false) {
                    saveBlock(names[index], block.code)
                })
            }
            box.addView(row)
        }

        // One answer always ends in exactly one file: the file itself, or one zip holding all of it.
        if (!single) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.addView(actionButton(getString(R.string.save_project), true) { saveProject(blocks, names) })
            box.addView(row)
        }
    }'''

sub(P, old, new)

# the zip message should list the names, which it already does; tighten the label
sub('app/src/main/res/values/strings.xml',
    '<string name="save_project">احفظ المشروع zip</string>',
    '<string name="save_project">احفظ المشروع كله (zip واحد)</string>')

print("single-file export wired")
