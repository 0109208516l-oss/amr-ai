import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/ScreenshotTest.kt'
s = io.open(p, encoding='utf-8').read()

a = """    @Test
    fun renderSettingsScreen() {
        seedChat()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        layoutRoot(activity)
        val card = activity.findViewById<View>(R.id.forbidden_card)
        activity.findViewById<ScrollView>(R.id.scroll).scrollTo(0, card.top - 6)
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-settings.png"))
    }"""

b = """    @Test
    fun renderSettingsTop() {
        seedChat()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-settings-engine.png"))
    }

    @Test
    fun renderSettingsScreen() {
        seedChat()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        layoutRoot(activity)
        val card = activity.findViewById<View>(R.id.forbidden_card)
        activity.findViewById<ScrollView>(R.id.scroll).scrollTo(0, card.top - 6)
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-settings.png"))
    }"""

assert a in s
s = s.replace(a, b, 1)

# seed the reference card state as "saved on the phone" so the render is honest about the feature
a2 = """        val store = SettingsStore(ctx)
        store.modelName = "AMR Ai\""""
b2 = """        val store = SettingsStore(ctx)
        store.modelName = "AMR Ai"
        store.engine = "gemini\""""
if a2 in s:
    s = s.replace(a2, b2, 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('screenshot test updated')
