import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/ServiceDispatchTest.kt'
s = io.open(p, encoding='utf-8').read()
a = """        val started = Shadows.shadowOf(activity as android.app.Application).let { null }
        val app"""
b = """        val app"""
if a in s:
    s = s.replace(a, b, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('cleaned')
