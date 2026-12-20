package com.manhazem.amrai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.util.concurrent.Executors

/**
 * Keeps a request running while the phone is locked or the app is in the background.
 *
 * The job lives here, not in the screen: the pipeline, the run-and-fix loop and the save all
 * finish with the screen off. A persistent notification shows the attempt it is on, a second one
 * says when it is done, and the answer is waiting in the conversation.
 */
class RunService : Service() {

    companion object {
        const val ACTION_RUN = "com.manhazem.amrai.action.RUN"
        const val EXTRA_TEXT = "text"
        const val CHANNEL = "amrai_runs"
        const val NOTIF_RUNNING = 41
        const val NOTIF_DONE = 42

        private const val NETWORK_RETRIES = 4

        fun start(context: Context, text: String) {
            val intent = Intent(context, RunService::class.java).apply {
                action = ACTION_RUN
                putExtra(EXTRA_TEXT, text)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val worker = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(EXTRA_TEXT)
        if (text.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIF_RUNNING, build("بشتغل على طلبك…", true))
        worker.execute {
            try {
                runJob(text)
            } finally {
                PipelineState.update(null)
                stopForegroundCompat()
                stopSelf()
            }
        }
        // If the system kills us, the request comes back instead of vanishing.
        return START_REDELIVER_INTENT
    }

    private fun runJob(text: String) {
        val store = SettingsStore(this)
        val local = store.engine == "local"
        val engine = if (local) LocalEngine(this) else null
        val responder: Responder = engine ?: GeminiResponder(store.apiKey, store.modelId)
        val pipeline = ChatPipeline(this)
        try {
            runLoop(pipeline, responder, local, text)
        } finally {
            // The model is half a gigabyte: it goes back the moment this job is over.
            engine?.close()
        }
    }

    private fun runLoop(pipeline: ChatPipeline, responder: Responder, local: Boolean, text: String) {

        var attempt = 0
        while (true) {
            attempt++
            val result = pipeline.answer(text, responder, local) { s ->
                PipelineState.update(s)
                notify(build(s, true))
            }
            if (result.ok) {
                ChatStore(this).add(Msg(result.text, false, false, false, result.links))
                done("خلص — الرد مستنيك في المحادثة.")
                return
            }
            val network = result.text.contains("نت") || result.text.contains("الاتصال") || result.text.contains("السيرفر")
            if (network && attempt < NETWORK_RETRIES) {
                val wait = 15_000L * attempt
                PipelineState.update("النت قطع — بحاول تاني بعد ${wait / 1000} ثانية…")
                notify(build("النت قطع — بحاول تاني…", true))
                try {
                    Thread.sleep(wait)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                continue
            }
            ChatStore(this).add(Msg(result.text, false, true))
            done(if (network) "النت قطع والطلب وقف." else "حصلت مشكلة — شوف المحادثة.")
            return
        }
    }

    private fun done(line: String) {
        PipelineState.update(null)
        ChatStore(this).add(Msg(line, false, false, true))
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_DONE, build(line, false))
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun notify(n: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_RUNNING, n)
    }

    private fun build(text: String, ongoing: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("AMR Ai")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentIntent(open)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, "AMR Ai", NotificationManager.IMPORTANCE_LOW)
        channel.description = "شغل AMR Ai وهو في الخلفية"
        nm.createNotificationChannel(channel)
    }
}
