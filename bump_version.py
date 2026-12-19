import io

p = '/downloads/amrai/app/build.gradle'
s = io.open(p, encoding='utf-8').read()
s = s.replace('versionCode 2', 'versionCode 3').replace('versionName "1.1"', 'versionName "1.2"')
io.open(p, 'w', encoding='utf-8').write(s)

p = '/downloads/amrai/app/src/main/res/values/strings.xml'
s = io.open(p, encoding='utf-8').read()
s = s.replace(
    '<string name="about_version">الإصدار 1.0 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.</string>',
    '<string name="about_version">الإصدار 1.2 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.</string>')
io.open(p, 'w', encoding='utf-8').write(s)
print('version bumped')
