package com.manhazem.amrai

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        /** Swapped out in tests so the chat flow can run without the network. */
        @Volatile
        var client: GeminiClient = GeminiClient()

        /** Tests set this so the model call happens on the calling thread. */
        @Volatile
        var inlineNetwork: Boolean = false
    }

    private lateinit var store: SettingsStore
    private lateinit var chat: ChatStore
    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var sendBtn: ImageButton
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = SettingsStore(this)
        chat = ChatStore(this)
        box = findViewById(R.id.messages)
        scroll = findViewById(R.id.scroll)
        input = findViewById(R.id.input)
        sendBtn = findViewById(R.id.send)
        title = findViewById(R.id.title)
        subtitle = findViewById(R.id.subtitle)

        findViewById<ImageButton>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        sendBtn.setOnClickListener { onSend() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                onSend()
                true
            } else {
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        title.text = store.modelName
        subtitle.text = getString(R.string.header_subtitle)
        box.removeAllViews()
        val all = chat.all()
        if (all.isEmpty()) {
            addBubble(getString(R.string.greeting).replace("{name}", store.modelName), false, false)
        } else {
            for (m in all) addBubble(m.text, m.fromUser, m.blocked)
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun addBubble(text: String, fromUser: Boolean, blocked: Boolean) {
        val row = layoutInflater.inflate(R.layout.item_message, box, false) as LinearLayout
        val bubble = row.findViewById<TextView>(R.id.bubble)
        bubble.text = text
        bubble.textDirection = View.TEXT_DIRECTION_RTL
        bubble.gravity = Gravity.START
        when {
            blocked -> {
                bubble.setBackgroundResource(R.drawable.bg_bubble_blocked)
                bubble.setTextColor(getColor(R.color.warn))
            }
            fromUser -> {
                bubble.setBackgroundResource(R.drawable.bg_bubble_user)
                bubble.setTextColor(getColor(R.color.user_text))
            }
            else -> {
                bubble.setBackgroundResource(R.drawable.bg_bubble_model)
                bubble.setTextColor(getColor(R.color.text))
            }
        }
        row.gravity = if (fromUser) Gravity.LEFT else Gravity.RIGHT
        box.addView(row)
    }

    /** Exposed so a render/test can push the screen without the network. */
    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return

        val blockedBy = if (store.filterEnabled) ForbiddenFilter.match(text, store.forbidden()) else null
        if (blockedBy != null) {
            // The blocked command is stored flagged, so it can never be sent as history later.
            chat.add(Msg(text, true, true))
            chat.add(Msg(getString(R.string.blocked_note).replace("{item}", blockedBy), false, true))
            render()
            return
        }

        chat.add(Msg(text, true))
        render()

        val key = store.apiKey
        if (key.isBlank()) {
            chat.add(Msg(getString(R.string.no_key), false, true))
            render()
            return
        }

        busy = true
        sendBtn.isEnabled = false
        val history = chat.all().filter { !it.blocked }
        val system = store.systemPrompt()
        val modelId = store.modelId
        if (inlineNetwork) {
            deliver(client.send(key, modelId, system, history))
        } else {
            io.execute {
                val result = client.send(key, modelId, system, history)
                ui.post { deliver(result) }
            }
        }
    }

    private fun deliver(result: Result<String>) {
        busy = false
        sendBtn.isEnabled = true
        result.fold(
            onSuccess = { chat.add(Msg(it, false)) },
            onFailure = { chat.add(Msg(it.message ?: getString(R.string.err_generic), false, true)) }
        )
        render()
    }

    private fun onSend() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || busy) return
        input.setText("")
        sendMessage(text)
    }
}
