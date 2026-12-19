import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


P = 'app/src/main/java/com/manhazem/amrai/SettingsActivity.kt'

sub(P, '''    private lateinit var deleteBtn: Button
    private var downloading = false''',
    '''    private lateinit var deleteBtn: Button
    private lateinit var referenceStatus: TextView
    private lateinit var referenceUrl: EditText
    private lateinit var referenceUpdate: Button
    private var downloading = false''')

sub(P, '''        deleteBtn = findViewById(R.id.deleteModel)''',
    '''        deleteBtn = findViewById(R.id.deleteModel)
        referenceStatus = findViewById(R.id.referenceStatus)
        referenceUrl = findViewById(R.id.referenceUrl)
        referenceUpdate = findViewById(R.id.referenceUpdate)
        referenceUrl.setText(store.referenceUrl)''')

sub(P, '''        refreshLocal()
        renderList()
    }''',
    '''        refreshLocal()
        refreshReference()
        referenceUpdate.setOnClickListener { updateReference() }
        findViewById<Button>(R.id.referenceReset).setOnClickListener {
            ReferenceStore(this).clearCache()
            refreshReference()
        }
        renderList()
    }

    private fun refreshReference() {
        val ref = ReferenceStore(this)
        val n = if (ref.hasCache()) ReferenceParser.parse(ref.cacheFile().readText(Charsets.UTF_8)).size else 0
        referenceStatus.text = if (n > 0) {
            "محفوظ على التليفون — $n قسم"
        } else {
            getString(R.string.reference_bundled)
        }
    }

    private fun updateReference() {
        store.referenceUrl = referenceUrl.text.toString()
        referenceUpdate.isEnabled = false
        referenceStatus.text = "بينزّل…"
        Thread {
            val result = ReferenceStore(this).refresh(store.referenceUrl)
            runOnUiThread {
                referenceUpdate.isEnabled = true
                refreshReference()
                Toast.makeText(
                    this,
                    if (result.isSuccess) "المرجع اتحدّث (${result.getOrNull()} قسم)" else (result.exceptionOrNull()?.message ?: "فشل"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }.start()
    }''')

print("patched settings activity for reference")
