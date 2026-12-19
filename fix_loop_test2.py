import io

p = '/downloads/amrai/app/src/test/java/com/manhazem/amrai/CodeFixLoopTest.kt'
s = io.open(p, encoding='utf-8').read()
a = '''        val outputs = ArrayList<TermuxOutput?>()
        for (i in 1..8) outputs.add(TermuxOutput("", "error number $i", 1))
        outputs.add(TermuxOutput("hi", "", 0))'''
b = '''        val outputs = ArrayList<TermuxOutput?>()
        val words = listOf(
            "missing quote", "unknown command", "permission denied", "no such file",
            "unexpected token", "bad substitution", "cannot execute", "segmentation fault"
        )
        for (w in words) outputs.add(TermuxOutput("", "bash: $w", 1))
        outputs.add(TermuxOutput("hi", "", 0))'''
assert a in s
s = s.replace(a, b, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('test fixed')
