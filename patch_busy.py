import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


sub('app/src/main/java/com/manhazem/amrai/MainActivity.kt',
    '''        } else {
            RunService.start(this, text)
        }''',
    '''        } else {
            RunService.start(this, text)
            // the service owns the job now; the screen stays usable and polls for the answer
            busy = false
            sendBtn.isEnabled = true
        }''')

sub('app/build.gradle', 'versionCode 3', 'versionCode 4')
sub('app/build.gradle', 'versionName "1.2"', 'versionName "1.3"')
sub('app/src/main/res/values/strings.xml',
    'الإصدار 1.2 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.',
    'الإصدار 1.3 — مكتوب Kotlin، ومفيش أي حاجة مخفية فيه.')

print("busy + version fixed")
