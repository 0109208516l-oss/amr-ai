import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/ScreenshotTest.kt'
s = io.open(p, encoding='utf-8').read()

a = """        add("اكتبلي إعلان قصير لمحل كشري في القاهرة", true)"""
b = """        add("اكتبلي سكريبت يطبع تحية", true)
        add("تمام. ده سكريبت بسيط:\\n```bash\\necho \\"أهلاً يا مان\\"\\n```", false)
        add("اكتبلي إعلان قصير لمحل كشري في القاهرة", true)"""
assert a in s
s = s.replace(a, b, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('seed updated')
