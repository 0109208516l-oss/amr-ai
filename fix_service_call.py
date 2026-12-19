import io

p = '/downloads/amrai/app/src/main/java/com/manhazem/amrai/RunService.kt'
s = io.open(p, encoding='utf-8').read()
a = "val result = pipeline.answer(text) { s ->"
b = "val result = pipeline.answer(text, responder, local) { s ->"
assert a in s
io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))
print('fixed call')
