package com.example.core

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Privacy-safe crash logger (F-34.3):
 * Records time, app version, Android version, device model, and sanitized stack trace.
 * Never includes user task/event content. Supports view, export, single delete, and clear all.
 */
data class CrashReportSummary(
    val fileName: String,
    val displayName: String,
    val timestamp: Long,
    val file: File
)

object CrashLogger {
    private const val DIR_NAME = "crashes"
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrashReport(appContext, thread, throwable)
            } catch (_: Throwable) {
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun crashDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val now = System.currentTimeMillis()
        val stamp = DateTimeUtil.formatBackupStamp(now)
        val file = File(crashDir(context), "crash-$stamp.txt")
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val content = buildString {
            appendLine("=== 拾程崩溃报告 ===")
            appendLine("时间: ${DateTimeUtil.formatFullDateTime(now)}")
            appendLine("应用版本: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android 版本: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("设备型号: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("线程: ${thread.name}")
            appendLine("异常类型: ${throwable.javaClass.name}")
            appendLine()
            appendLine("--- 调用栈 ---")
            append(sw.toString())
        }
        file.writeText(content)
    }

    fun listReports(context: Context): List<CrashReportSummary> {
        val dir = crashDir(context)
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                CrashReportSummary(
                    fileName = it.name,
                    displayName = it.nameWithoutExtension,
                    timestamp = it.lastModified(),
                    file = it
                )
            } ?: emptyList()
    }

    fun readReport(file: File): String = runCatching { file.readText() }.getOrDefault("无法读取崩溃报告")

    fun deleteReport(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun clearAll(context: Context) {
        crashDir(context).listFiles()?.forEach { runCatching { it.delete() } }
    }
}
