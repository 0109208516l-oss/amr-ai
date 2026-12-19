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
import android.widget.TextView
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

        nameInput.setText(store.modelName)
        personaInput.setText(store.persona)
        keyInput.setText(store.apiKey)
        modelInput.setText(store.modelId)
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
        renderList()
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun save() {
        store.modelName = nameInput.text.toString()
        store.persona = personaInput.text.toString()
        store.apiKey = keyInput.text.toString()
        store.modelId = modelInput.text.toString()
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
