import io

p = '/downloads/amrai/app/src/main/java/com/manhazem/amrai/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
a = """        chat.add(Msg(text, true))
        render()

        if (!local && store.apiKey.isBlank()) {"""
b = """        chat.add(Msg(text, true))
        render()

        val local = store.engine == "local"
        if (!local && store.apiKey.isBlank()) {"""
assert a in s
s = s.replace(a, b, 1)
a2 = """        val history = chat.all().filter { !it.blocked }
        val local = store.engine == "local"
        val sections"""
b2 = """        val history = chat.all().filter { !it.blocked }
        val sections"""
assert a2 in s
s = s.replace(a2, b2, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('fixed')
