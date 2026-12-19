import io

p = '/downloads/amrai/app/src/main/java/com/manhazem/amrai/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
a = """        bubble.text = text
        bubble.textDirection = View.TEXT_DIRECTION_RTL"""
b = """        bubble.text = ChatMarkdown.render(text)
        bubble.textDirection = View.TEXT_DIRECTION_RTL"""
assert a in s
s = s.replace(a, b, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('markdown wired')
