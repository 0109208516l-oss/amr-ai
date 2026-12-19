import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# ---- Msg: remember that a line is program output, not the model talking ----
sub('app/src/main/java/com/manhazem/amrai/Msg.kt',
    '''data class Msg(val text: String, val fromUser: Boolean, val blocked: Boolean = false) {''',
    '''data class Msg(
    val text: String,
    val fromUser: Boolean,
    val blocked: Boolean = false,
    val output: Boolean = false
) {''')

sub('app/src/main/java/com/manhazem/amrai/Msg.kt',
    '''        .put("b", blocked)
        .toString()''',
    '''        .put("b", blocked)
        .put("o", output)
        .toString()''')

sub('app/src/main/java/com/manhazem/amrai/Msg.kt',
    '''            return Msg(o.optString("t"), o.optBoolean("u"), o.optBoolean("b"))''',
    '''            return Msg(o.optString("t"), o.optBoolean("u"), o.optBoolean("b"), o.optBoolean("o"))''')

# ---- manifest: permission, Termux visibility, receiver ----
sub('app/src/main/AndroidManifest.xml',
    '''    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />''',
    '''    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="com.termux.permission.RUN_COMMAND" />

    <queries>
        <package android:name="com.termux" />
    </queries>''')

sub('app/src/main/AndroidManifest.xml',
    '''        <activity
            android:name=".SettingsActivity"''',
    '''        <receiver
            android:name=".TermuxResultReceiver"
            android:exported="false" />

        <activity
            android:name=".SettingsActivity"''')

# ---- strings ----
sub('app/src/main/res/values/strings.xml',
    '''    <string name="engine_card">المخ</string>''',
    '''    <string name="run_code">شغّل الكود في Termux</string>
    <string name="cannot_run">مش هقدر أشغّل لغة «%1$s» — بشتغل bash و python3 بس.</string>
    <string name="run_output">نتيجة التنفيذ:</string>
    <string name="engine_card">المخ</string>''')

print("msg, manifest, strings patched")
