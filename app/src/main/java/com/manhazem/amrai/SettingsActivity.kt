package com.manhazem.amrai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class SettingsActivity : AppCompatActivity() {

    private lateinit var store: SettingsStore
    private lateinit var nameInput: EditText
    private lateinit var personaInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var filterSwitch: SwitchCompat
    private lateinit var filterLabel: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var newItem: EditText
    private lateinit var showKey: CheckBox
    private lateinit var engineGroup: RadioGroup
    private lateinit var engineGemini: RadioButton
    private lateinit var engineLocal: RadioButton
    private lateinit var localStatus: TextView
    private lateinit var localProgress: ProgressBar
    private lateinit var downloadBtn: Button
    private lateinit var deleteBtn: Button
    private lateinit var githubTokenInput: EditText
    private lateinit var githubStatus: TextView
    private lateinit var referenceStatus: TextView
    private lateinit var referenceUrl: EditText
    private lateinit var referenceUpdate: Button
    private var downloading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        store = SettingsStore(this)

        nameInput = findViewById(R.id.nameInput)
        personaInput = findViewById(R.id.personaInput)
        keyInput = findViewById(R.id.keyInput)
        modelInput = findViewById(R.id.modelInput)
        filterSwitch = findViewById(R.id.filterSwitch)
        filterLabel = findViewById(R.id.filterLabel)
        listBox = findViewById(R.id.forbiddenList)
        newItem = findViewById(R.id.newItem)
        showKey = findViewById(R.id.showKey)
        engineGroup = findViewById(R.id.engineGroup)
        engineGemini = findViewById(R.id.engineGemini)
        engineLocal = findViewById(R.id.engineLocal)
        localStatus = findViewById(R.id.localStatus)
        localProgress = findViewById(R.id.localProgress)
        downloadBtn = findViewById(R.id.downloadModel)
        deleteBtn = findViewById(R.id.deleteModel)
        githubTokenInput = findViewById(R.id.githubTokenInput)
        githubStatus = findViewById(R.id.githubStatus)
        referenceStatus = findViewById(R.id.referenceStatus)
        referenceUrl = findViewById(R.id.referenceUrl)
        referenceUpdate = findViewById(R.id.referenceUpdate)
        referenceUrl.setText(store.referenceUrl)

        nameInput.setText(store.modelName)
        personaInput.setText(store.persona)
        keyInput.setText(store.apiKey)
        modelInput.setText(store.modelId)
        // Empty means "the built-in key is doing the work"; the field is only for his own key.
        githubTokenInput.setText(if (store.githubTokenIsHis) store.githubToken else "")
        showGitHubState()
        // Saved as he types, so the next message already searches with the token - no restart.
        githubTokenInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                store.githubToken = e?.toString().orEmpty()
                showGitHubState()
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        filterSwitch.isChecked = store.filterEnabled
        filterLabel.text = getString(if (store.filterEnabled) R.string.filter_on else R.string.filter_off)

        filterSwitch.setOnCheckedChangeListener { _, checked ->
            store.filterEnabled = checked
            filterLabel.text = getString(if (checked) R.string.filter_on else R.string.filter_off)
            renderList()
        }

        showKey.setOnCheckedChangeListener { _, checked ->
            keyInput.inputType = if (checked) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            keyInput.setSelection(keyInput.text.length)
        }

        findViewById<Button>(R.id.addItem).setOnClickListener { addItem() }
        findViewById<ImageButton>(R.id.back).setOnClickListener {
            save()
            finish()
        }
        findViewById<TextView>(R.id.repoLink).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://" + getString(R.string.repo_url))))
            } catch (e: Exception) {
                // no browser, nothing to do
            }
        }
        if (store.engine == "local") engineLocal.isChecked = true else engineGemini.isChecked = true
        engineGroup.setOnCheckedChangeListener { _, checkedId ->
            store.engine = if (checkedId == R.id.engineLocal) "local" else "gemini"
        }
        downloadBtn.setOnClickListener { startDownload() }
        deleteBtn.setOnClickListener {
            LocalModel(this).delete()
            // Deleting the model also takes him back to Gemini, so he is never left with a
            // local engine that has nothing to run.
            store.engine = "gemini"
            engineGemini.isChecked = true
            refreshLocal()
            Toast.makeText(this, getString(R.string.local_removed), Toast.LENGTH_SHORT).show()
        }
        refreshLocal()
        refreshReference()
        referenceUpdate.setOnClickListener { updateReference() }
        findViewById<Button>(R.id.referenceReset).setOnClickListener {
            ReferenceStore(this).clearCache()
            refreshReference()
        }
        renderList()
    }

    private fun refreshReference() {
        val ref = ReferenceStore(this)
        val n = if (ref.hasCache()) ReferenceParser.parse(ref.cacheFile().readText(Charsets.UTF_8)).size else 0
        referenceStatus.text = if (n > 0) {
            "محفوظ على التليفون — $n قسم"
        } else {
            getString(R.string.reference_bundled)
        }
    }

    private fun updateReference() {
        store.referenceUrl = referenceUrl.text.toString()
        referenceUpdate.isEnabled = false
        referenceStatus.text = "بينزّل…"
        Thread {
            val result = ReferenceStore(this).refresh(store.referenceUrl)
            runOnUiThread {
                referenceUpdate.isEnabled = true
                refreshReference()
                Toast.makeText(
                    this,
                    if (result.isSuccess) "المرجع اتحدّث (${result.getOrNull()} قسم)" else (result.exceptionOrNull()?.message ?: "فشل"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }.start()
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

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun showGitHubState() {
        githubStatus.setText(
            when {
                store.githubTokenIsHis -> R.string.github_state_token
                store.githubToken.isNotBlank() -> R.string.github_state_baked
                else -> R.string.github_state_anon
            }
        )
    }

    private fun save() {
        store.modelName = nameInput.text.toString()
        store.persona = personaInput.text.toString()
        store.apiKey = keyInput.text.toString()
        store.modelId = modelInput.text.toString()
        store.githubToken = githubTokenInput.text.toString()
    }

    private fun renderList() {
        listBox.removeAllViews()
        listBox.alpha = if (store.filterEnabled) 1f else 0.45f
        val items = store.forbidden()
        if (items.isEmpty()) {
            val tv = TextView(this)
            tv.text = getString(R.string.empty_list)
            tv.setTextColor(getColor(R.color.text_dim))
            tv.textSize = 12f
            tv.setPadding(6, 16, 6, 16)
            listBox.addView(tv)
            return
        }
        items.forEachIndexed { index, item ->
            val row = layoutInflater.inflate(R.layout.item_forbidden, listBox, false)
            row.findViewById<TextView>(R.id.itemText).text = item
            row.findViewById<ImageButton>(R.id.editItem).setOnClickListener { editItem(index) }
            row.findViewById<ImageButton>(R.id.deleteItem).setOnClickListener { deleteItem(index) }
            listBox.addView(row)
        }
    }

    private fun addItem() {
        val text = newItem.text.toString().trim()
        if (text.isEmpty()) return
        val items = store.forbidden().toMutableList()
        if (items.none { it == text }) items.add(text)
        store.setForbidden(items)
        newItem.setText("")
        renderList()
    }

    private fun editItem(index: Int) {
        val items = store.forbidden().toMutableList()
        if (index !in items.indices) return
        val field = EditText(this)
        field.setText(items[index])
        field.setTextColor(getColor(R.color.text))
        field.setSelection(field.text.length)
        AlertDialog.Builder(this)
            .setTitle(R.string.edit_title)
            .setView(field)
            .setPositiveButton(R.string.save) { _, _ ->
                val value = field.text.toString().trim()
                if (value.isNotEmpty()) {
                    items[index] = value
                    store.setForbidden(items)
                    renderList()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun deleteItem(index: Int) {
        val items = store.forbidden().toMutableList()
        if (index !in items.indices) return
        items.removeAt(index)
        store.setForbidden(items)
        renderList()
    }
}
