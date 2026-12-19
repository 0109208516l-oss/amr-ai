import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# manifest: service + permissions
sub('app/src/main/AndroidManifest.xml',
    '''    <uses-permission android:name="com.termux.permission.RUN_COMMAND" />''',
    '''    <uses-permission android:name="com.termux.permission.RUN_COMMAND" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />''')

sub('app/src/main/AndroidManifest.xml',
    '''        <receiver
            android:name=".TermuxResultReceiver"''',
    '''        <service
            android:name=".RunService"
            android:exported="false"
            android:foregroundServiceType="dataSync" />

        <receiver
            android:name=".TermuxResultReceiver"''')

P = 'app/src/main/java/com/manhazem/amrai/MainActivity.kt'

# poll for new messages while the screen is open, and mirror the service status
sub(P, '''    private val pendingRuns = HashSet<Int>()''',
    '''    private val pendingRuns = HashSet<Int>()
    private var lastCount = -1
    private val statusListener: (String?) -> Unit = { s -> ui.post { showStatus(s) } }
    private val poller = object : Runnable {
        override fun run() {
            val count = ChatStore(this@MainActivity).all().size
            if (count != lastCount) {
                lastCount = count
                render()
            }
            ui.postDelayed(this, 700)
        }
    }''')

sub(P, '''    override fun onResume() {
        super.onResume()
        render()
    }''',
    '''    override fun onResume() {
        super.onResume()
        render()
        lastCount = chat.all().size
        PipelineState.listen(statusListener)
        showStatus(PipelineState.status)
        ui.postDelayed(poller, 700)
        askForNotificationPermission()
    }

    override fun onPause() {
        ui.removeCallbacks(poller)
        PipelineState.stopListening(statusListener)
        super.onPause()
    }

    private fun askForNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 11)
            }
        }
    }''')

# the real path goes through the background service; tests keep the inline path
sub(P, '''        if (inlineNetwork) {
            deliver(work())
        } else {
            io.execute {
                val result = work()
                ui.post { deliver(result) }
            }
        }''',
    '''        if (responderOverride != null || inlineNetwork) {
            if (inlineNetwork) {
                deliver(work())
            } else {
                io.execute {
                    val result = work()
                    ui.post { deliver(result) }
                }
            }
        } else {
            RunService.start(this, text)
        }''')

print("service wired")
