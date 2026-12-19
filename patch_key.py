import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# 1) the key is injected at build time from a gitignored file, so it ships in the APK
#    but never lands in the public repo
sub('app/build.gradle',
    '''android {
    namespace 'com.manhazem.amrai'
    compileSdk 34''',
    '''def geminiKey = ""
def keyFile = file("../gemini_key.txt")
if (keyFile.exists()) {
    geminiKey = keyFile.text.trim()
}

android {
    namespace 'com.manhazem.amrai'
    compileSdk 34''')

sub('app/build.gradle',
    '''        versionCode 4
        versionName "1.3"''',
    '''        versionCode 5
        versionName "1.4"
        buildConfigField "String", "GEMINI_KEY", "\\"${geminiKey}\\""''')

sub('app/build.gradle',
    '''    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17''',
    '''    buildFeatures {
        buildConfig true
    }

    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17''')

# 2) the store hands the baked key back on a fresh install, and only an explicit
#    empty save means "no key"
sub('app/src/main/java/com/manhazem/amrai/SettingsStore.kt',
    '''        const val DEFAULT_NAME = "AMR Ai"''',
    '''        const val DEFAULT_NAME = "AMR Ai"

        /** Baked in at build time from the key file, so a fresh install just works. */
        val DEFAULT_API_KEY: String = BuildConfig.GEMINI_KEY''')

sub('app/src/main/java/com/manhazem/amrai/SettingsStore.kt',
    '''    var apiKey: String
        get() = prefs.getString("key", "") ?: ""
        set(value) {
            prefs.edit().putString("key", value.trim()).apply()
        }''',
    '''    var apiKey: String
        get() = if (prefs.contains("key")) {
            prefs.getString("key", "") ?: ""
        } else {
            DEFAULT_API_KEY
        }
        set(value) {
            prefs.edit().putString("key", value.trim()).apply()
        }''')

# 3) about card version
sub('app/src/main/res/values/strings.xml',
    'الإصدار 1.3 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.',
    'الإصدار 1.4 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.')

print("key wired into the build")
