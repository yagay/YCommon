package com.yagay.common

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Callers own permissions, report contents, and confirmation. Validate all names before writing. */
object ReportZip {
    private val segment = Regex("[A-Za-z0-9_.-]{1,100}")
    private fun validSegment(name: String) = name.matches(segment) && name != "." && name != ".."

    /** Flat report layout retained for existing callers. */
    @JvmStatic fun write(stream: OutputStream, sections: Map<String, String>) {
        writeValidated(stream, sections, false)
    }

    /** Preserve existing report directory layout without accepting absolute or traversal paths. */
    @JvmStatic fun writeTree(stream: OutputStream, sections: Map<String, String>) {
        writeValidated(stream, sections, true)
    }

    private fun writeValidated(stream: OutputStream, sections: Map<String, String>, nested: Boolean) {
        require(sections.keys.all { name ->
            name.length <= 512 && if (nested) name.split('/').all(::validSegment) else validSegment(name)
        }) { "Invalid report entry name" }
        if (nested) {
            require(sections.keys.none { name ->
                name.indices.any { index -> name[index] == '/' && name.substring(0, index) in sections }
            }) { "Report entry conflicts with a directory" }
        }
        ZipOutputStream(stream).use { zip ->
            for ((name, text) in sections) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }
}
