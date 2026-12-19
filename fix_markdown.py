import io

p = '/downloads/amrai/app/src/main/java/com/manhazem/amrai/ChatMarkdown.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("import android.text.style.StyleSpan", "import android.text.style.TypefaceSpan")
s = s.replace("out.setSpan(StyleSpan(Typeface.MONOSPACE), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)",
              'out.setSpan(TypefaceSpan("monospace"), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)')
s = s.replace("import android.graphics.Typeface\n", "")
io.open(p, 'w', encoding='utf-8').write(s)
print('fixed')
