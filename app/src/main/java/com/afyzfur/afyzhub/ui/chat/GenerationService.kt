package com.afyzfur.afyzhub.ui.chat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzhub.chat.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.java.KoinJavaComponent

/** One application-owned request. Only the database subscription belongs to a screen.
 * All entry points are on Main; reserve the job before running any user code. */
class GenerationTasks(private val app: Context? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Mutex()
    internal val conversation = MutableStateFlow<Long?>(null)
    internal val loading = MutableStateFlow(false)
    internal val phase = MutableStateFlow(SendPhase.IDLE)
    internal val error = MutableStateFlow<String?>(null)
    internal var activeConversation: Long? = null
    internal var job: Job? = null
        private set

    // A first reply may finish after the submitting screen was destroyed.
    private val titles = mutableMapOf<Long, Job>()

    internal fun cancelTitle(id: Long) { titles.remove(id)?.cancel() }

    internal fun updateTitle(id: Long, update: suspend CoroutineScope.() -> Unit) {
        cancelTitle(id)
        val title = scope.launch(start = CoroutineStart.LAZY) {
            try { coroutineScope(update) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Keep the fallback title on metadata failure. */ }
        }
        titles[id] = title
        title.invokeOnCompletion { titles.remove(id, title) }
        title.start()
    }

    internal suspend fun settleIfIdle(settle: suspend () -> Unit) {
        if (job != null) return
        writes.withLock { if (job == null) settle() }
    }

    internal fun start(request: suspend () -> Unit) {
        if (job != null) return
        val next = scope.launch(start = CoroutineStart.LAZY) {
            try {
                writes.withLock { request() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error.value = failure.message ?: "操作失败，请稍后重试"
            }
        }
        activeConversation = conversation.value
        job = next
        loading.value = true
        phase.value = SendPhase.CONNECTING
        error.value = null
        next.invokeOnCompletion {
            if (job === next) {
                activeConversation = null
                job = null
                phase.value = SendPhase.IDLE
                loading.value = false
            }
        }
        // Start synchronously from the submit event, before the first suspension.
        if (app != null) {
            try {
                app.startForegroundService(Intent(app, GenerationService::class.java))
            } catch (_: IllegalStateException) {
                protectionDenied()
            } catch (_: SecurityException) {
                protectionDenied()
            }
        }
        next.start()
    }

    internal fun protectionDenied() {
        if (job != null) error.value = "系统未允许后台运行，请保持应用在前台直到回复完成"
    }

    internal fun stop() {
        job?.cancel()
        // Cancellation flushes the last deltas before the completion callback frees the slot.
        loading.value = false
        phase.value = SendPhase.IDLE
    }
}

/** A service intent contains neither chat data nor a command to replay a paid request. */
class GenerationService : Service() {
    private val tasks by lazy { KoinJavaComponent.get<GenerationTasks>(GenerationTasks::class.java) }
    private var completion: DisposableHandle? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = requireNotNull(getSystemService(NotificationManager::class.java))
        val channel = NotificationChannel("reply_generation", "回复生成", NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
        val notice = Notification.Builder(this, channel.id)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("正在生成回复…")
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false).build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(41, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(41, notice)
        } catch (_: RuntimeException) {
            tasks.protectionDenied()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        completion?.dispose()
        val running = tasks.job
        // Even an immediate error must promote first. A delayed old stop can never
        // stop a newer start or remove its notification.
        if (running == null) finish(startId)
        else completion = running.invokeOnCompletion { main.post { finish(startId) } }
        return START_NOT_STICKY
    }

    private fun finish(startId: Int) {
        if (stopSelfResult(startId)) stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        tasks.error.value = "后台运行时间已用完，已停止生成并保留收到的内容"
        tasks.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        completion?.dispose()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
