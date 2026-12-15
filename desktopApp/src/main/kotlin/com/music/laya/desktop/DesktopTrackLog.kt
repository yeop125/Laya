package com.music.laya.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The few lines a resolve has to say about itself. */
internal object DesktopTrackLog {

    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** `$XDG_STATE_HOME/laya/desktop.log`, or the usual default under $HOME. */
    private val file: Path? by lazy {
        runCatching {
            val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
                ?: "${System.getProperty("user.home")}/.local/state"
            val directory = Path.of(state, "laya")
            Files.createDirectories(directory)
            directory.resolve("desktop.log").also(::rollIfLarge)
        }.getOrNull()
    }

    /**
     * The log used to grow for good, every run appended to the one file. Past [MAX_BYTES] at
     * launch it becomes `desktop.old.log` (replacing the one before), so the last few days stay.
     */
    private fun rollIfLarge(log: Path) {
        runCatching {
            if (Files.exists(log) && Files.size(log) > MAX_BYTES) {
                Files.move(
                    log,
                    log.resolveSibling("desktop.old.log"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }
    }

    private const val MAX_BYTES = 10L * 1024 * 1024

    /**
     * The lines carry only the time; each run, and each new day of a run left open past midnight,
     * opens with the date, so a day can be told apart.
     */
    @Volatile
    private var datedFor: java.time.LocalDate? = null

    /**
     * Written on a thread of its own: the audio thread logs too (a transition, a converter), and an
     * open-append-close per line on Windows could hold it up long enough to be heard.
     */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "laya-log").apply { isDaemon = true }
    }

    fun log(line: String) {
        val stamped = "${LocalTime.now().format(clock)}  $line"
        val today = java.time.LocalDate.now()
        if (datedFor != today) {
            datedFor = today
            log0("===== $today · Laya ${System.getProperty("laya.version").orEmpty()} =====")
        }
        log0(stamped)
    }

    private fun log0(stamped: String) {
        runCatching {
            writer.execute {
                println("Laya: $stamped")
                val target = file ?: return@execute
                runCatching {
                    Files.writeString(
                        target,
                        stamped + System.lineSeparator(),
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND,
                    )
                }
            }
        }
    }
}
