package com.mkasberg.nightstand.system

import android.util.Log
import java.io.File
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * A plain-text log of night/day mode changes and light-sensor samples, kept on the device so it can be
 * pulled with adb long after the fact (see the README). One line per event: local time, category, message.
 */
interface EventLog {
    fun log(category: String, message: String)

    companion object {
        /** Discards everything (tests, previews). */
        val NONE: EventLog = object : EventLog {
            override fun log(category: String, message: String) = Unit
        }
    }
}

/**
 * Appends to `nightstand-events.log` in [dir]. When the file passes [maxBytes] it becomes
 * `nightstand-events.log.1` (replacing the older one), so the log never takes more than about twice that.
 * Writes happen on a background thread, in order; failures are logged to logcat and otherwise ignored.
 */
class FileEventLog(
    private val dir: File,
    private val clock: Clock,
    private val maxBytes: Long = MAX_BYTES,
    /** Also echoes each line here (logcat by default). */
    private val echo: (String) -> Unit = { Log.i(TAG, it) },
) : EventLog {
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "event-log").apply { isDaemon = true } }

    val file: File get() = File(dir, FILE_NAME)

    override fun log(category: String, message: String) {
        val line = "${ZonedDateTime.now(clock).format(TIME)} $category $message\n"
        echo(line.trimEnd())
        executor.execute { append(line) }
    }

    private fun append(line: String) {
        try {
            dir.mkdirs()
            val f = file
            if (f.length() > maxBytes) f.renameTo(File(dir, "$FILE_NAME.1"))
            f.appendText(line)
        } catch (e: Exception) {
            echo("could not write the event log: $e")
        }
    }

    /** Blocks until everything logged so far is written (tests). */
    fun flush() {
        executor.submit {}.get()
    }

    companion object {
        const val FILE_NAME = "nightstand-events.log"
        private const val MAX_BYTES = 1_000_000L
        private const val TAG = "EventLog"
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssxxx")
    }
}
