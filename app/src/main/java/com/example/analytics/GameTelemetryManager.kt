package com.example.analytics

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AnalyticsEventRecord(
    val timestamp: String,
    val name: String,
    val details: String
)

data class ErrorReportRecord(
    val timestamp: String,
    val tag: String,
    val message: String,
    val isFatal: Boolean
)

data class TelemetrySnapshot(
    val avgFps: Int = 60,
    val droppedFrames: Int = 0,
    val usedMemoryMb: Int = 0,
    val maxMemoryMb: Int = 0,
    val totalEventsCount: Int = 0,
    val totalErrorsCount: Int = 0,
    val recentEvents: List<AnalyticsEventRecord> = emptyList(),
    val recentErrors: List<ErrorReportRecord> = emptyList()
)

/**
 * Player Behavior Analytics, Live Performance Telemetry, and Crash/Error Reporter.
 * Persists structured JSON event and error logs locally in internal app storage and installs
 * a chained uncaught exception handler so crashes are captured before process termination.
 */
class GameTelemetryManager(context: Context) {

    companion object {
        private const val TAG = "NeonPulseTelemetry"
        private const val LOG_FILE_NAME = "neon_pulse_telemetry.json"
        private const val MAX_EVENTS = 120
        private const val MAX_ERRORS = 40
    }

    private val appContext = context.applicationContext
    private val logFile = File(appContext.filesDir, LOG_FILE_NAME)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val events = ArrayDeque<AnalyticsEventRecord>(MAX_EVENTS)
    private val errors = ArrayDeque<ErrorReportRecord>(MAX_ERRORS)

    private var avgFps: Int = 60
    private var droppedFrames: Int = 0
    private var lastJankLogTimeMs: Long = 0L

    private val _snapshot = MutableStateFlow(TelemetrySnapshot())
    val snapshot: StateFlow<TelemetrySnapshot> = _snapshot.asStateFlow()

    init {
        loadFromDiskAsync()
        installCrashHandler()
        logEvent("session_start", mapOf("version" to "1.0"))
    }

    fun logEvent(name: String, params: Map<String, Any> = emptyMap()) {
        val ts = nowFormatted()
        val detailText = if (params.isEmpty()) {
            "—"
        } else {
            params.entries.joinToString(" • ") { "${it.key}=${it.value}" }
        }
        Log.i(TAG, "[EVENT] $name | $detailText")
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(AnalyticsEventRecord(ts, name, detailText))
        }
        publishAndPersist()
    }

    fun recordError(tag: String, message: String, throwable: Throwable? = null, isFatal: Boolean = false) {
        val ts = nowFormatted()
        val stackSnippet = throwable?.let { t ->
            val sw = StringWriter()
            t.printStackTrace(PrintWriter(sw))
            sw.toString().lineSequence().take(3).joinToString(" | ")
        }
        val combined = if (stackSnippet != null) "$message ($stackSnippet)" else message
        Log.e(TAG, "[ERROR][$tag] $combined", throwable)

        synchronized(lock) {
            if (errors.size >= MAX_ERRORS) errors.removeFirst()
            errors.addLast(ErrorReportRecord(ts, tag, combined, isFatal))
        }

        if (isFatal) {
            persistSync()
        } else {
            publishAndPersist()
        }
    }

    fun updateRuntimeMetrics(currentFps: Int, totalDroppedFrames: Int) {
        avgFps = currentFps.coerceIn(0, 120)
        droppedFrames = totalDroppedFrames.coerceAtLeast(0)

        // Log performance jank warning at most once every 30 seconds if FPS drops sharply
        val nowMs = System.currentTimeMillis()
        if (avgFps in 1..40 && nowMs - lastJankLogTimeMs > 30_000L) {
            lastJankLogTimeMs = nowMs
            logEvent("frame_drop_warning", mapOf("fps" to avgFps, "dropped" to droppedFrames))
        } else {
            publishSnapshotOnly()
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            events.clear()
            errors.clear()
            droppedFrames = 0
        }
        publishAndPersist()
    }

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                recordError(
                    tag = "UncaughtException:${thread.name}",
                    message = throwable.message ?: throwable.javaClass.simpleName,
                    throwable = throwable,
                    isFatal = true
                )
            } catch (_: Exception) {
                // Never interfere with system crash termination
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun publishSnapshotOnly() {
        val runtime = Runtime.getRuntime()
        val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt().coerceAtLeast(1)
        val maxMb = (runtime.maxMemory() / (1024 * 1024)).toInt().coerceAtLeast(usedMb)
        val snap = synchronized(lock) {
            TelemetrySnapshot(
                avgFps = avgFps,
                droppedFrames = droppedFrames,
                usedMemoryMb = usedMb,
                maxMemoryMb = maxMb,
                totalEventsCount = events.size,
                totalErrorsCount = errors.size,
                recentEvents = events.reversed().take(25),
                recentErrors = errors.reversed().take(15)
            )
        }
        _snapshot.value = snap
    }

    private fun publishAndPersist() {
        publishSnapshotOnly()
        ioScope.launch {
            persistSync()
        }
    }

    private fun persistSync() {
        try {
            val root = JSONObject()
            val evArr = JSONArray()
            val errArr = JSONArray()
            synchronized(lock) {
                for (e in events) {
                    evArr.put(
                        JSONObject()
                            .put("ts", e.timestamp)
                            .put("name", e.name)
                            .put("details", e.details)
                    )
                }
                for (err in errors) {
                    errArr.put(
                        JSONObject()
                            .put("ts", err.timestamp)
                            .put("tag", err.tag)
                            .put("message", err.message)
                            .put("fatal", err.isFatal)
                    )
                }
            }
            root.put("events", evArr)
            root.put("errors", errArr)
            logFile.writeText(root.toString())
        } catch (_: Exception) {
            // Disk write errors should never crash gameplay
        }
    }

    private fun loadFromDiskAsync() {
        ioScope.launch {
            try {
                if (!logFile.exists()) return@launch
                val text = logFile.readText()
                if (text.isBlank()) return@launch
                val root = JSONObject(text)
                val evArr = root.optJSONArray("events")
                val errArr = root.optJSONArray("errors")
                synchronized(lock) {
                    if (evArr != null) {
                        for (i in 0 until evArr.length()) {
                            val obj = evArr.optJSONObject(i) ?: continue
                            if (events.size >= MAX_EVENTS) events.removeFirst()
                            events.addLast(
                                AnalyticsEventRecord(
                                    timestamp = obj.optString("ts", ""),
                                    name = obj.optString("name", ""),
                                    details = obj.optString("details", "")
                                )
                            )
                        }
                    }
                    if (errArr != null) {
                        for (i in 0 until errArr.length()) {
                            val obj = errArr.optJSONObject(i) ?: continue
                            if (errors.size >= MAX_ERRORS) errors.removeFirst()
                            errors.addLast(
                                ErrorReportRecord(
                                    timestamp = obj.optString("ts", ""),
                                    tag = obj.optString("tag", ""),
                                    message = obj.optString("message", ""),
                                    isFatal = obj.optBoolean("fatal", false)
                                )
                            )
                        }
                    }
                }
                publishSnapshotOnly()
            } catch (_: Exception) {
                // Ignore corrupted cache
            }
        }
    }

    private fun nowFormatted(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }
}
