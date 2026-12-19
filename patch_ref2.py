import io
import os

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# 1) no bundling
asset = ROOT + 'app/src/main/assets/programming.md'
if os.path.exists(asset):
    os.remove(asset)
try:
    os.rmdir(ROOT + 'app/src/main/assets')
except OSError:
    pass

# 2) MediaPipe options: setTopK is not in 0.10.35
sub('app/src/main/java/com/manhazem/amrai/LocalEngine.kt',
    '''            .setMaxTokens(512)
            .setTopK(40)
            .setTemperature(0.7f)''',
    '''            .setMaxTokens(512)
            .setTemperature(0.7f)''')

# 3) strings: the reference is downloaded, not bundled
sub('app/src/main/res/values/strings.xml',
    '<string name="reference_bundled">النسخة اللي جوه التطبيق — بتشتغل من غير نت.</string>',
    '<string name="reference_bundled">بيتنزّل من النت أول مرة تحتاجه، وبعدها محفوظ على التليفون.</string>')
sub('app/src/main/res/values/strings.xml',
    '<string name="reference_reset">رجّع نسخة التطبيق</string>',
    '<string name="reference_reset">امسح النسخة المحفوظة</string>')

# 4) settings store: default link
sub('app/src/main/java/com/manhazem/amrai/SettingsStore.kt',
    '''    var referenceUrl: String
        get() = prefs.getString("refUrl", "") ?: ""''',
    '''    var referenceUrl: String
        get() = prefs.getString("refUrl", ReferenceStore.DEFAULT_URL) ?: ReferenceStore.DEFAULT_URL''')

# 5) MainActivity: build the reference slice inside the background work
sub('app/src/main/java/com/manhazem/amrai/MainActivity.kt',
    '''        val history = chat.all().filter { !it.blocked }
        val sections = try {
            ReferenceStore(this).sections()
        } catch (e: Exception) {
            emptyList()
        }
        val system = PromptBuilder.build(store.systemPrompt(), text, sections, local)
        val responder = responder()
        if (inlineNetwork) {
            deliver(responder.respond(system, history))
        } else {
            io.execute {
                val result = responder.respond(system, history)
                ui.post { deliver(result) }
            }
        }''',
    '''        val history = chat.all().filter { !it.blocked }
        val base = store.systemPrompt()
        val refUrl = store.referenceUrl
        val responder = responder()
        val work = {
            val sections = try {
                ReferenceStore(this).sectionsFor(text, refUrl)
            } catch (e: Exception) {
                emptyList()
            }
            responder.respond(PromptBuilder.build(base, text, sections, local), history)
        }
        if (inlineNetwork) {
            deliver(work())
        } else {
            io.execute {
                val result = work()
                ui.post { deliver(result) }
            }
        }''')

print("patched engine, store, main")
