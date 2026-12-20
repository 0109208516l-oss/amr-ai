package com.manhazem.amrai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        /** Swapped out in tests so the chat flow can run without the network or a real model. */
        @Volatile
        var responderOverride: Responder? = null

        /** Tests set this so the model call happens on the calling thread. */
        @Volatile
        var inlineNetwork: Boolean = false

        /** Swapped out in tests so a GitHub search never leaves the machine. */
        @Volatile
        var searchOverride: CodeSearch? = null
    }

    /** What the pipeline hands back: the words, and where they came from. */
    data class Answer(val text: String, val links: List<Link>)

    private lateinit var store: SettingsStore
    private lateinit var chat: ChatStore
    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var sendBtn: ImageButton
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var statusView: TextView
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var busy = false
    private var localEngine: LocalEngine? = null
    private val pendingRuns = HashSet<Int>()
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
    }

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
        statusView = findViewById(R.id.status)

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
        lastCount = chat.all().size
        PipelineState.listen(statusListener)
        showStatus(PipelineState.status)
        ui.postDelayed(poller, 700)
        askForNotificationPermission()
        reportLastBrainDeath()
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
    }

    /**
     * The brain process died the last time he used the local model. Android kept the reason:
     * signal, abort text, the step it was on. That line goes in the chat, once, copyable.
     */
    private fun reportLastBrainDeath() {
        val report = try {
            EngineExit.takeNew(this)
        } catch (e: Throwable) {
            null
        }
        if (report.isNullOrBlank()) return
        chat.add(Msg(getString(R.string.brain_report, report), false, false, true))
        render()
    }

    private fun render() {
        title.text = store.modelName
        subtitle.text = if (store.engine == "local") {
            getString(R.string.engine_local)
        } else {
            getString(R.string.header_subtitle)
        }
        box.removeAllViews()
        val all = chat.all()
        if (all.isEmpty()) {
            addBubble(getString(R.string.greeting).replace("{name}", store.modelName), false, false)
        } else {
            for (m in all) addBubble(m.text, m.fromUser, m.blocked, m.output, m.links, m.localBroken)
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun actionButton(label: String, accent: Boolean, onClick: () -> Unit): Button {
        val btn = Button(this)
        btn.text = label
        btn.isAllCaps = false
        btn.textSize = 12f
        btn.setTextColor(getColor(if (accent) R.color.accent_ink else R.color.text_dim))
        btn.setBackgroundResource(if (accent) R.drawable.bg_chip else R.drawable.bg_item)
        val density = resources.displayMetrics.density
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            (40 * density).toInt()
        )
        lp.topMargin = (2 * density).toInt()
        lp.marginStart = (6 * density).toInt()
        btn.layoutParams = lp
        btn.setPadding(22, 0, 22, 0)
        btn.setOnClickListener { onClick() }
        return btn
    }

    private fun addCodeActions(blocks: List<CodeBlock>) {
        val names = FileNames.forAnswer(blocks)
        val single = blocks.size == 1

        blocks.forEachIndexed { index, block ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.layoutDirection = View.LAYOUT_DIRECTION_RTL
            if (block.runner != null) {
                row.addView(actionButton(getString(R.string.run_code), true) { runInTermux(block) })
            } else if (single) {
                row.addView(
                    actionButton(getString(R.string.cannot_run, block.lang.ifBlank { "؟" }), false) {}
                )
            }
            row.addView(actionButton(getString(R.string.copy_code), false) { copyCode(block.code) })
            if (single) {
                row.addView(actionButton(getString(R.string.save_file) + " " + names[index], false) {
                    saveBlock(names[index], block.code)
                })
            }
            box.addView(row)
        }

        // One answer always ends in exactly one file: the file itself, or one zip holding all of it.
        if (!single) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.addView(actionButton(getString(R.string.save_project), true) { saveProject(blocks, names) })
            box.addView(row)
        }
    }

    private fun copyCode(code: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("AMR Ai", code))
        toast(getString(R.string.copied))
    }

    private fun saveBlock(name: String, code: String) {
        val result = FileSaver(this).saveText(name, code)
        result.fold(
            onSuccess = { chat.add(Msg(getString(R.string.saved_ok, name), false, false, true)); render() },
            onFailure = { toast(getString(R.string.save_failed, it.message ?: "")) }
        )
    }

    private fun saveProject(blocks: List<CodeBlock>, names: List<String>) {
        val files = blocks.mapIndexed { i, b -> names[i] to b.code }
        val result = FileSaver(this).saveZip("amr-ai-project.zip", files)
        result.fold(
            onSuccess = {
                chat.add(
                    Msg(getString(R.string.saved_ok, "amr-ai-project.zip (" + names.joinToString(", ") + ")"), false, false, true)
                )
                render()
            },
            onFailure = { toast(getString(R.string.save_failed, it.message ?: "")) }
        )
    }

    private fun toast(text: String) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun runInTermux(block: CodeBlock) {
        val runner = TermuxRunner(this)
        if (!runner.isInstalled()) {
            chat.add(Msg(runner.missingTermuxMessage(), false, false, true))
            render()
            return
        }
        val id = ((System.currentTimeMillis() / 1000) % 100000).toInt()
        pendingRuns.add(id)
        runner.run(id, block) { output ->
            ui.post {
                if (pendingRuns.remove(id)) {
                    val text = when {
                        output == null -> runner.notEnabledMessage()
                        output.exitCode == 0 && output.stderr.isBlank() -> output.stdout.ifBlank { "(خلص من غير مخرجات)" }
                        else -> output.stdout.trim() + (if (output.stderr.isBlank()) "" else "\n" + output.stderr.trim())
                    }
                    chat.add(Msg(getString(R.string.run_output) + "\n" + text, false, false, true))
                    render()
                }
            }
        }
        ui.postDelayed({
            if (pendingRuns.remove(id)) {
                TermuxResults.unregister(id)
                chat.add(Msg(getString(R.string.run_output) + "\n" + runner.notEnabledMessage(), false, false, true))
                render()
            }
        }, 20000)
    }

    private fun addBubble(
        text: String,
        fromUser: Boolean,
        blocked: Boolean,
        output: Boolean = false,
        links: List<Link> = emptyList(),
        localBroken: Boolean = false
    ) {
        val row = layoutInflater.inflate(R.layout.item_message, box, false) as LinearLayout
        val bubble = row.findViewById<TextView>(R.id.bubble)
        bubble.text = ChatMarkdown.render(text)
        bubble.textDirection = View.TEXT_DIRECTION_RTL
        // he can long-press and copy any line, including the brain's diagnostic
        bubble.setTextIsSelectable(true)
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
        if (output) {
            // a diagnostic line is Latin codes: read it left to right
            bubble.textDirection = View.TEXT_DIRECTION_LTR
            bubble.setBackgroundResource(R.drawable.bg_bubble_model)
            bubble.setTextColor(getColor(R.color.text_dim))
            bubble.typeface = android.graphics.Typeface.MONOSPACE
            bubble.textSize = 12.5f
        }
        row.gravity = if (fromUser) Gravity.LEFT else Gravity.RIGHT
        box.addView(row)

        if (!fromUser && !blocked && !output) {
            val blocks = CodeBlocks.extract(text)
            if (blocks.isNotEmpty()) addCodeActions(blocks)
        }
        if (!fromUser && !blocked && links.isNotEmpty()) addSources(links)
        if (localBroken) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.RIGHT
            row.addView(
                actionButton(getString(R.string.local_clear_switch), true) { clearLocalModel() }
            )
            box.addView(row)
        }
    }

    /** Never leaves him stuck: the model goes, the brain goes back to Gemini, and he is told. */
    private fun clearLocalModel() {
        try {
            LocalModel(this).delete()
        } catch (e: Exception) {
            // nothing to delete is the same outcome
        }
        localEngine?.close()
        localEngine = null
        store.engine = "gemini"
        chat.add(Msg(getString(R.string.local_removed), false, false, true))
        render()
    }

    /** The places the answer came from, as buttons that open in the browser. */
    private fun addSources(links: List<Link>) {
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.RIGHT
        val density = resources.displayMetrics.density
        val head = TextView(this)
        head.text = getString(R.string.sources_head)
        head.textSize = 11f
        head.setTextColor(getColor(R.color.text_dim))
        head.setPadding(0, (6 * density).toInt(), 0, 0)
        column.addView(head)
        for (l in links) {
            val chip = actionButton(l.label, false) { openUrl(l.url) }
            chip.maxLines = 1
            chip.ellipsize = android.text.TextUtils.TruncateAt.END
            chip.maxWidth = (300 * density).toInt()
            column.addView(chip)
        }
        box.addView(column)
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (e: Exception) {
            toast(getString(R.string.no_browser))
        }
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

        val local = store.engine == "local"
        if (!local && store.apiKey.isBlank()) {
            chat.add(Msg(getString(R.string.no_key), false, true))
            render()
            return
        }
        if (local && responderOverride == null && !LocalModel(this).isReady()) {
            chat.add(Msg(getString(R.string.local_not_ready), false, true))
            render()
            return
        }

        busy = true
        sendBtn.isEnabled = false
        val history = chat.all().filter { !it.blocked }
        val base = store.systemPrompt()
        val refUrl = store.referenceUrl
        val responder = responder()
        val search = searchOverride ?: GitHubSearch(store.githubToken)
        val work = {
            val sections = try {
                ReferenceStore(this).sectionsFor(text, refUrl)
            } catch (e: Exception) {
                emptyList()
            }
            var hits: List<GhHit> = emptyList()
            var searchNote: String? = null
            if (GitHubSearch.shouldSearch(text)) {
                try {
                    val found = search.search(text)
                    hits = found.hits
                    searchNote = found.note
                } catch (e: Exception) {
                    searchNote = null
                }
            }
            val links = ChatPipeline.linkList(hits)
            if (local) ui.post { showStatus(getString(R.string.local_loading)) }
            val first = responder.respond(PromptBuilder.build(base, text, sections, local, hits), history)
            if (local) ui.post { showStatus(null) }
            first.mapCatching { answer ->
                val loop = CodeFixLoop(responder, TermuxRunner(this), local)
                val outcome = loop.run(answer) { s -> ui.post { showStatus(s) } }
                ui.post { showStatus(null) }
                val body = if (outcome.note != null) {
                    outcome.answer + "\n\n— " + outcome.note
                } else {
                    val (reviewed, note) = CodeReviewer.review(responder, answer, local)
                    if (note != null) reviewed + "\n\n— " + note else reviewed
                }
                Answer(if (searchNote != null) body + "\n\n— " + searchNote else body, links)
            }
        }
        if (responderOverride != null || inlineNetwork) {
            if (inlineNetwork) {
                deliver(work(), local)
            } else {
                io.execute {
                    val result = work()
                    ui.post { deliver(result, local) }
                }
            }
        } else {
            RunService.start(this, text)
            // the service owns the job now; the screen stays usable and polls for the answer
            busy = false
            sendBtn.isEnabled = true
        }
    }

    private fun showStatus(text: String?) {
        if (text == null) {
            statusView.visibility = View.GONE
            statusView.text = ""
        } else {
            statusView.visibility = View.VISIBLE
            statusView.text = text
        }
    }

    private fun responder(): Responder {
        responderOverride?.let { return it }
        return if (store.engine == "local") {
            localEngine ?: LocalEngine(this).also { localEngine = it }
        } else {
            GeminiResponder(store.apiKey, store.modelId)
        }
    }

    override fun onDestroy() {
        localEngine?.close()
        localEngine = null
        super.onDestroy()
    }

    /** The phone is short on memory: the model goes before the system decides to kill the app. */
    override fun onTrimMemory(level: Int) {
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            localEngine?.close()
        }
        super.onTrimMemory(level)
    }

    private fun deliver(result: Result<Answer>, local: Boolean = false) {
        busy = false
        sendBtn.isEnabled = true
        result.fold(
            onSuccess = { chat.add(Msg(it.text, false, false, false, it.links)) },
            onFailure = {
                chat.add(
                    Msg(it.message ?: getString(R.string.err_generic), false, true, false, emptyList(), local)
                )
            }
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
