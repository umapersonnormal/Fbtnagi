package com.camfbt.app.diagnostics

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Nível de um registro de log. */
enum class LogLevel { INFO, WARN, ERROR }

/** Um registro do log interno do app. */
data class LogEntry(val timeMillis: Long, val level: LogLevel, val tag: String, val message: String) {
    /** Linha de texto, ex.: "14:03:22.511 [INFO] OSC: pacote enviado". */
    fun format(): String = "${TIME.format(Instant.ofEpochMilli(timeMillis))} [$level] $tag: $message"

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
    }
}

/**
 * Log interno do app: guarda os últimos [MAX_ENTRIES] registros na memória
 * para mostrar na tela e copiar com o botão "Copiar logs". Nada sai do celular.
 */
object AppLog {
    private const val MAX_ENTRIES = 500
    private const val ANDROID_TAG = "CamFBT"

    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Registros atuais, do mais antigo para o mais novo. */
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun i(tag: String, message: String) = add(LogLevel.INFO, tag, message)
    fun w(tag: String, message: String) = add(LogLevel.WARN, tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) {
        val full = if (error != null) "$message (${error::class.java.simpleName}: ${error.message})" else message
        add(LogLevel.ERROR, tag, full)
    }

    private fun add(level: LogLevel, tag: String, message: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message)
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
            buffer.addLast(entry)
            _entries.value = buffer.toList()
        }
        when (level) {
            LogLevel.INFO -> Log.i(ANDROID_TAG, "$tag: $message")
            LogLevel.WARN -> Log.w(ANDROID_TAG, "$tag: $message")
            LogLevel.ERROR -> Log.e(ANDROID_TAG, "$tag: $message")
        }
    }

    /** Texto completo para colar na conversa: cabeçalho (aparelho/versão) + todas as linhas. */
    fun exportText(header: String): String = buildString {
        appendLine(header)
        appendLine("----")
        entries.value.forEach { appendLine(it.format()) }
    }

    /** Apaga tudo (usado nos testes). */
    fun clear() = synchronized(lock) {
        buffer.clear()
        _entries.value = emptyList()
    }
}
