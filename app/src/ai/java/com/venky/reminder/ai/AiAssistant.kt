package com.venky.reminder.ai

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.storage.StorageManager
import android.util.Log
import androidx.core.content.edit
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import com.venky.reminder.model.AiAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Gemma 4 E2B (Apache-2.0), downloaded once by Android's download manager (Wi-Fi only by
 * default, resumable, progress in the notification shade), checked against its SHA-256, and
 * run on the phone with LiteRT-LM. Nothing the user says leaves the phone.
 */
class AiAssistant(private val context: Context, private val scope: CoroutineScope) : VoiceAi {

    private val dir: File? = context.getExternalFilesDir(DIR)
    private val modelFile: File? = dir?.let { File(it, MODEL_NAME) }
    private val partFile: File? = dir?.let { File(it, PART_NAME) }
    private val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val downloads = context.getSystemService(DownloadManager::class.java)

    private val _status = MutableStateFlow<AiStatus>(AiStatus.NotDownloaded)
    override val status: StateFlow<AiStatus> = _status.asStateFlow()

    override val isReady: Boolean get() = _status.value is AiStatus.Ready

    private val engineLock = Mutex()
    private var engine: Engine? = null
    private var engineBackend: String? = null
    private var watchJob: Job? = null

    /** Remembered so a GPU that can't run the model isn't tried again on every request. */
    private var gpuFailed: Boolean
        get() = prefs.getBoolean(KEY_GPU_FAILED, false)
        set(value) = prefs.edit { putBoolean(KEY_GPU_FAILED, value) }
    private var idleJob: Job? = null

    private var downloadId: Long
        get() = prefs.getLong(KEY_DOWNLOAD_ID, -1)
        set(value) = prefs.edit { putLong(KEY_DOWNLOAD_ID, value) }

    /** Whether the current download may use mobile data. */
    private var allowMetered: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_METERED, false)
        set(value) = prefs.edit { putBoolean(KEY_ALLOW_METERED, value) }

    private var removedByUser: Boolean
        get() = prefs.getBoolean(KEY_REMOVED, false)
        set(value) = prefs.edit { putBoolean(KEY_REMOVED, value) }

    // --- download ---

    override fun start() {
        when {
            modelFile == null -> _status.value = AiStatus.Failed("Phone storage isn't available right now.")
            modelFile.exists() -> _status.value = ready()
            removedByUser -> _status.value = AiStatus.NotDownloaded
            downloadId >= 0 -> watch() // already queued or running, maybe from before a restart
            else -> enqueue(allowMetered = false)
        }
    }

    override fun useMobileData() = enqueue(allowMetered = true)

    override fun download() {
        removedByUser = false
        enqueue(allowMetered = false)
    }

    override fun remove() {
        removedByUser = true
        cancelDownload()
        scope.launch {
            engineLock.withLock { closeEngine() }
            modelFile?.delete()
            partFile?.delete()
            _status.value = AiStatus.NotDownloaded
        }
    }

    private fun enqueue(allowMetered: Boolean) {
        val dir = dir ?: return
        cancelDownload()
        partFile?.delete()
        if (freeBytes(dir) < MODEL_BYTES + SPACE_MARGIN_BYTES) {
            _status.value = AiStatus.Failed("The AI needs about 2.9 GB of free space. Free some up, then tap Try again.")
            return
        }
        val request = DownloadManager.Request(Uri.parse(MODEL_URL))
            .setDestinationInExternalFilesDir(context, DIR, PART_NAME)
            .setAllowedOverMetered(allowMetered)
            .setAllowedOverRoaming(false)
            .setTitle("NeverForget AI model")
            .setDescription("One-time download, about 2.6 GB")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        downloadId = downloads.enqueue(request)
        this.allowMetered = allowMetered
        _status.value = AiStatus.Downloading(0, MODEL_BYTES)
        watch()
    }

    /** Free space, counting cache files Android would clear to make room. */
    private fun freeBytes(dir: File): Long = try {
        val storage = context.getSystemService(StorageManager::class.java)
        storage.getAllocatableBytes(storage.getUuidForPath(dir))
    } catch (_: Exception) {
        dir.usableSpace
    }

    private fun cancelDownload() {
        watchJob?.cancel()
        watchJob = null
        if (downloadId >= 0) downloads.remove(downloadId)
        downloadId = -1
    }

    /** Follows the download while the app runs; a download that finished meanwhile is picked up at start. */
    private fun watch() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            while (!refresh()) delay(POLL_MS)
        }
    }

    /** Updates [status] from the download manager; true once the download is over either way. */
    private suspend fun refresh(): Boolean {
        val id = downloadId
        if (id < 0) return true
        val row = downloads.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) {
                null
            } else {
                Row(
                    status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                    done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                )
            }
        }
        if (row == null) {
            // Cancelled from the notification shade, or cleared by the system.
            downloadId = -1
            _status.value = AiStatus.Failed("The download was cancelled.")
            return true
        }
        when (row.status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                verifyAndInstall()
                return true
            }
            DownloadManager.STATUS_FAILED -> {
                Log.w(TAG, "Download failed, reason ${row.reason}")
                downloads.remove(id)
                downloadId = -1
                _status.value = AiStatus.Failed("The download didn't finish (error ${row.reason}). Check your connection and tap Try again.")
                return true
            }
            DownloadManager.STATUS_PAUSED -> _status.value = when (row.reason) {
                DownloadManager.PAUSED_QUEUED_FOR_WIFI -> AiStatus.WaitingForWifi
                DownloadManager.PAUSED_WAITING_FOR_NETWORK, DownloadManager.PAUSED_WAITING_TO_RETRY -> AiStatus.WaitingForNetwork
                else -> AiStatus.Downloading(row.done, row.total.takeIf { it > 0 } ?: MODEL_BYTES)
            }
            // "Pending" doesn't say why; the connection does.
            DownloadManager.STATUS_PENDING -> _status.value = waitingReason()
                ?: AiStatus.Downloading(row.done, row.total.takeIf { it > 0 } ?: MODEL_BYTES)
            else -> _status.value = AiStatus.Downloading(row.done, row.total.takeIf { it > 0 } ?: MODEL_BYTES)
        }
        return false
    }

    private fun waitingReason(): AiStatus? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return AiStatus.WaitingForNetwork
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return if (!allowMetered && !unmetered) AiStatus.WaitingForWifi else null
    }

    private class Row(val status: Int, val reason: Int, val done: Long, val total: Long)

    /** Only a file with exactly the published size and SHA-256 is used. */
    private suspend fun verifyAndInstall() {
        val part = partFile ?: return
        val model = modelFile ?: return
        _status.value = AiStatus.Verifying
        val ok = withContext(Dispatchers.IO) {
            if (part.length() != MODEL_BYTES || sha256(part) != MODEL_SHA256) {
                false
            } else {
                model.delete()
                part.renameTo(model)
            }
        }
        // Forget the finished download (the file has moved, so nothing is deleted).
        downloads.remove(downloadId)
        downloadId = -1
        if (ok) {
            _status.value = ready()
        } else {
            part.delete()
            _status.value = AiStatus.Failed("The download was damaged. Tap Try again.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1 shl 20).use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun ready() = AiStatus.Ready((modelFile?.length() ?: 0) / 1_000_000)

    // --- understanding ---

    override suspend fun interpret(text: String, now: ZonedDateTime, titles: List<String>): AiAction? =
        withContext(Dispatchers.Default) {
            if (!isReady) return@withContext null
            engineLock.withLock {
                val engine = try {
                    loadEngine()
                } catch (e: Throwable) {
                    Log.w(TAG, "Model didn't start", e)
                    _status.value = AiStatus.Failed("The AI couldn't start on this phone. It needs about 2 GB of free memory.")
                    return@withContext null
                }
                try {
                    ask(engine, text, now, titles)
                } catch (e: Throwable) {
                    Log.w(TAG, "Model failed on $engineBackend", e)
                    if (engineBackend != "GPU") return@withContext null
                    // Some GPUs load the model but can't run it; the CPU always can.
                    gpuFailed = true
                    closeEngine()
                    try {
                        ask(loadEngine(), text, now, titles)
                    } catch (e2: Throwable) {
                        Log.w(TAG, "Model failed on CPU too", e2)
                        null
                    }
                } finally {
                    closeWhenIdle()
                }
            }
        }

    private fun ask(engine: Engine, text: String, now: ZonedDateTime, titles: List<String>): AiAction? {
        val config = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt(now, titles)),
            tools = AiAction.TOOLS.map { (name, json) -> tool(DeclaredTool(name, json)) },
            // The app shows a confirm card instead of acting straight away.
            automaticToolCalling = false,
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
        )
        return engine.createConversation(config).use { conversation ->
            val started = System.currentTimeMillis()
            val reply = conversation.sendMessage(text)
            Log.d(TAG, "\"$text\" -> ${reply.toolCalls} / \"$reply\" in ${System.currentTimeMillis() - started} ms on $engineBackend")
            reply.toolCalls.firstNotNullOfOrNull { AiAction.from(it.name, it.arguments) }
        }
    }

    /** The model holds ~2 GB of memory; let it go when voice isn't being used. */
    private fun closeWhenIdle() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_CLOSE_MS)
            engineLock.withLock { closeEngine() }
        }
    }

    private fun loadEngine(): Engine {
        engine?.let { return it }
        val path = requireNotNull(modelFile).path
        // GPU is much faster where it works; otherwise the CPU always does.
        val backends = if (gpuFailed) listOf(Backend.CPU()) else listOf(Backend.GPU(), Backend.CPU())
        val created = backends.firstNotNullOfOrNull { backend ->
            try {
                Engine(EngineConfig(modelPath = path, backend = backend, cacheDir = context.cacheDir.path))
                    .also { it.initialize() }
                    .also {
                        engineBackend = backend.name
                        Log.i(TAG, "Model loaded on ${backend.name}")
                    }
            } catch (e: Throwable) {
                Log.w(TAG, "Backend ${backend.name} failed", e)
                if (backend is Backend.CPU) throw e
                null
            }
        }
        return requireNotNull(created).also { engine = it }
    }

    private fun closeEngine() {
        engine?.close()
        engine = null
        engineBackend = null
    }

    private fun systemPrompt(now: ZonedDateTime, titles: List<String>): String = buildString {
        append("You control a reminders app. Turn the user's request into exactly one function call. ")
        append("Now: ${now.format(NOW_FORMAT)}. ")
        append("For \"when\", use a short English phrase with a clock time, such as \"in 15 minutes\", ")
        append("\"tomorrow at 9 am\", \"friday at 6 pm\" or \"every monday at 7 am\"; never a date in numbers. ")
        append("Turn vague times into clock times: morning 9 am, noon 12 pm, after lunch 2 pm, ")
        append("afternoon 3 pm, evening 6 pm, tonight 9 pm. Keep exact minutes: quarter past three is 3:15 pm, ")
        append("half past six is 6:30. Only include a day if the user said one. ")
        append("Make \"title\" a short, clean task name, without words like \"remind me\" or \"ping me\". ")
        if (titles.isNotEmpty()) {
            append("Existing reminders: ")
            append(titles.take(MAX_TITLES).joinToString("; "))
            append(". When the user means one of these, use its exact title.")
        }
    }

    /** A declaration only: with automatic tool calling off, the app runs nothing here. */
    private class DeclaredTool(private val name: String, private val json: String) : OpenApiTool {
        override fun getToolDescriptionJsonString() = json
        override fun execute(paramsJsonString: String) = """{"status":"shown to the user to confirm"}"""
    }

    private companion object {
        const val TAG = "AiAssistant"
        const val DIR = "ai"

        // Pinned to one published revision, checked by size and SHA-256 before use.
        const val MODEL_NAME = "gemma-4-E2B-it.litertlm"
        const val PART_NAME = "$MODEL_NAME.part"
        const val MODEL_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
            "3d48132a00cf76de57d926de30f5c5c5ed9b8c0d/gemma-4-E2B-it.litertlm"
        const val MODEL_BYTES = 2_588_147_712L
        const val MODEL_SHA256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c"
        const val SPACE_MARGIN_BYTES = 300L * 1024 * 1024

        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_REMOVED = "removed_by_user"
        const val KEY_ALLOW_METERED = "allow_metered"
        const val KEY_GPU_FAILED = "gpu_failed"
        const val POLL_MS = 1_500L
        const val IDLE_CLOSE_MS = 2 * 60_000L
        const val MAX_TITLES = 30
        val NOW_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d yyyy, h:mm a")
    }
}
