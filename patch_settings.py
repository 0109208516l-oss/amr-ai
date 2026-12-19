import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:60])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


card = '''            <!-- ===== المخ ===== -->
            <LinearLayout
                android:id="@+id/engine_card"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:background="@drawable/bg_card"
                android:padding="16dp">

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/engine_card"
                    android:textColor="@color/accent"
                    android:textSize="13sp"
                    android:textStyle="bold" />

                <RadioGroup
                    android:id="@+id/engineGroup"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:orientation="vertical">

                    <RadioButton
                        android:id="@+id/engineGemini"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:buttonTint="@color/accent"
                        android:text="@string/engine_gemini"
                        android:textColor="@color/text"
                        android:textSize="14sp" />

                    <RadioButton
                        android:id="@+id/engineLocal"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:buttonTint="@color/accent"
                        android:text="@string/engine_local"
                        android:textColor="@color/text"
                        android:textSize="14sp" />
                </RadioGroup>

                <TextView
                    android:id="@+id/localStatus"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="6dp"
                    android:text="@string/local_none"
                    android:textColor="@color/text_dim"
                    android:textSize="12sp" />

                <ProgressBar
                    android:id="@+id/localProgress"
                    style="?android:attr/progressBarStyleHorizontal"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:max="100"
                    android:progressTint="@color/accent"
                    android:visibility="gone" />

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:orientation="horizontal">

                    <Button
                        android:id="@+id/downloadModel"
                        android:layout_width="wrap_content"
                        android:layout_height="44dp"
                        android:background="@drawable/bg_chip"
                        android:minWidth="0dp"
                        android:paddingStart="16dp"
                        android:paddingEnd="16dp"
                        android:text="@string/local_download"
                        android:textAllCaps="false"
                        android:textColor="@color/accent_ink"
                        android:textSize="13sp"
                        android:textStyle="bold" />

                    <Button
                        android:id="@+id/deleteModel"
                        android:layout_width="wrap_content"
                        android:layout_height="44dp"
                        android:layout_marginStart="8dp"
                        android:background="@drawable/bg_item"
                        android:minWidth="0dp"
                        android:paddingStart="16dp"
                        android:paddingEnd="16dp"
                        android:text="@string/local_delete"
                        android:textAllCaps="false"
                        android:textColor="@color/text_dim"
                        android:textSize="13sp"
                        android:visibility="gone" />
                </LinearLayout>

                <TextView
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:lineSpacingExtra="3dp"
                    android:text="@string/local_hint"
                    android:textColor="@color/text_dim"
                    android:textSize="11sp" />
            </LinearLayout>

            <!-- ===== الموديل ===== -->'''

sub('app/src/main/res/layout/activity_settings.xml', '            <!-- ===== الموديل ===== -->', card)

sub('app/src/main/java/com/manhazem/amrai/SettingsActivity.kt',
    '''import android.widget.LinearLayout
import android.widget.TextView''',
    '''import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast''')

sub('app/src/main/java/com/manhazem/amrai/SettingsActivity.kt',
    '''    private lateinit var showKey: CheckBox''',
    '''    private lateinit var showKey: CheckBox
    private lateinit var engineGroup: RadioGroup
    private lateinit var engineGemini: RadioButton
    private lateinit var engineLocal: RadioButton
    private lateinit var localStatus: TextView
    private lateinit var localProgress: ProgressBar
    private lateinit var downloadBtn: Button
    private lateinit var deleteBtn: Button
    private var downloading = false''')

sub('app/src/main/java/com/manhazem/amrai/SettingsActivity.kt',
    '''        showKey = findViewById(R.id.showKey)''',
    '''        showKey = findViewById(R.id.showKey)
        engineGroup = findViewById(R.id.engineGroup)
        engineGemini = findViewById(R.id.engineGemini)
        engineLocal = findViewById(R.id.engineLocal)
        localStatus = findViewById(R.id.localStatus)
        localProgress = findViewById(R.id.localProgress)
        downloadBtn = findViewById(R.id.downloadModel)
        deleteBtn = findViewById(R.id.deleteModel)''')

sub('app/src/main/java/com/manhazem/amrai/SettingsActivity.kt',
    '''        renderList()
    }

    override fun onPause() {''',
    '''        if (store.engine == "local") engineLocal.isChecked = true else engineGemini.isChecked = true
        engineGroup.setOnCheckedChangeListener { _, checkedId ->
            store.engine = if (checkedId == R.id.engineLocal) "local" else "gemini"
        }
        downloadBtn.setOnClickListener { startDownload() }
        deleteBtn.setOnClickListener {
            LocalModel(this).delete()
            refreshLocal()
        }
        refreshLocal()
        renderList()
    }

    private fun refreshLocal() {
        val model = LocalModel(this)
        if (downloading) return
        if (model.isReady()) {
            localStatus.text = getString(R.string.local_ready, model.sizeMb())
            downloadBtn.visibility = android.view.View.GONE
            deleteBtn.visibility = android.view.View.VISIBLE
            localProgress.visibility = android.view.View.GONE
        } else {
            localStatus.text = getString(R.string.local_none)
            downloadBtn.visibility = android.view.View.VISIBLE
            deleteBtn.visibility = android.view.View.GONE
        }
    }

    private fun startDownload() {
        if (downloading) return
        downloading = true
        downloadBtn.isEnabled = false
        localProgress.visibility = android.view.View.VISIBLE
        localProgress.progress = 0
        Thread {
            val result = LocalModel(this).download { pct, _ ->
                runOnUiThread {
                    if (pct >= 0) {
                        localProgress.progress = pct
                        localStatus.text = getString(R.string.local_downloading, pct)
                    }
                }
            }
            runOnUiThread {
                downloading = false
                downloadBtn.isEnabled = true
                refreshLocal()
                Toast.makeText(
                    this,
                    if (result.isSuccess) "الموديل نزل وجاهز" else (result.exceptionOrNull()?.message ?: "النزيل فشل"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }.start()
    }

    override fun onPause() {''')

print("patched settings layout + activity")
