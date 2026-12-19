import io

p = '/downloads/amrai/app/src/main/java/com/manhazem/amrai/LocalEngine.kt'
s = io.open(p, encoding='utf-8').read()
a = """            .setMaxTokens(512)
            .setTemperature(0.7f)
            .setMaxNumImages(0)"""
b = """            .setMaxTokens(512)
            .setMaxTopK(40)
            .setMaxNumImages(0)"""
assert a in s
io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))
print('ok')
