package com.yagay.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.function.Consumer
import java.util.function.Supplier

/** Non-UI diagnostic export transport shared by Compose diagnostic views. */
object CommonDiagnosticExport {
    @JvmStatic fun createExportIntent(): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "application/zip"
        putExtra(Intent.EXTRA_TITLE, "YCommon-diagnostic-${java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.zip")
    }

    /** Call on a worker after the user selects a destination; propagates failure to caller. */
    @JvmStatic fun writeExport(context: Context, uri: Uri, snapshot: Supplier<Map<String, String>>) {
        require(uri.scheme == "content") { "Storage Access Framework content URI required" }
        val sections = snapshot.get()
        require(sections.isNotEmpty()) { "Empty diagnostic snapshot" }
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open export destination")
        stream.use { ReportZip.writeTree(it, sections) }
    }

    /** Optional streaming export for an engine's full-history writer. */
    @JvmStatic fun writeFullExport(context: Context, uri: Uri, writer: Consumer<java.io.OutputStream>) {
        require(uri.scheme == "content")
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open export destination")
        stream.use { writer.accept(it) }
    }
}
