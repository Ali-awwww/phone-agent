package com.example.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.util.Locale

/**
 * فحص مجلد يختاره المستخدم بـ SAF (1.0.99، نسخة Play):
 * قراءة وتقرير فقط — لا حذف من مجلد SAF في هذه النسخة
 * (الحذف الدائم بلا سلة ٧ أيام لا يُخفى عن المستخدم؛
 * فجوة مصرّحة في الواجهة والدليل وstore/).
 *
 * حدود صريحة: حدّ عناصر وعمق حتى لا يعلق الفحص في شجرة
 * ضخمة، وإن بُلغ الحد يُصرَّح في التقرير أن الفحص جزئي.
 */
data class SafScanEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val childCount: Int = -1
)

data class SafScanReport(
    val rootName: String,
    val totalEntries: Int,
    val emptyFolders: List<String>,
    val largeFiles: List<SafScanEntry>,
    val temporaryFiles: List<SafScanEntry>,
    val duplicateFiles: List<SafScanEntry>,
    val truncated: Boolean
) {
    fun toArabicSummaryText(): String = buildString {
        appendLine("تقرير فحص مجلد اخترته بنفسك (SAF — قراءة فقط): «$rootName»")
        appendLine("• عناصر مفحوصة: $totalEntries")
        appendLine("• مجلدات فارغة: ${emptyFolders.size}")
        appendLine(
            "• ملفات كبيرة: ${largeFiles.size} " +
                "(${formatFileSize(largeFiles.sumOf { it.sizeBytes })})"
        )
        appendLine("• ملفات مؤقتة: ${temporaryFiles.size}")
        appendLine(
            "• ملفات مكررة بالاسم والحجم: ${duplicateFiles.size} " +
                "(${formatFileSize(duplicateFiles.sumOf { it.sizeBytes })})"
        )
        if (truncated) {
            appendLine("• تنبيه: بُلغ حدّ الفحص فالتقرير جزئي لا شامل للمجلد كله.")
        }
        fun preview(title: String, names: List<String>) {
            if (names.isNotEmpty()) {
                appendLine("$title: " + names.take(8).joinToString("، "))
            }
        }
        preview("أمثلة مجلدات فارغة", emptyFolders)
        preview("أمثلة ملفات كبيرة", largeFiles.map { it.name })
        preview("أمثلة ملفات مؤقتة", temporaryFiles.map { it.name })
        append(
            "لم يُحذف أي عنصر: حذف مجلد SAF غير متاح في " +
                "نسخة Play هذه — احذف ما تريد من تطبيق " +
                "الملفات، أو استخدم نسخة GitHub بسلة ٧ أيام."
        )
    }
}

object SafTreeScanner {

    const val MAX_ENTRIES = 5000
    const val MAX_DEPTH = 12
    const val LARGE_THRESHOLD_BYTES = 50L * 1024L * 1024L

    private val TEMP_EXTENSIONS = setOf(
        "tmp", "temp", "cache", "log", "bak", "old", "part", "crdownload"
    )

    /** تصنيف نقي قابل للاختبار بلا Android. */
    fun classify(
        rootName: String,
        entries: List<SafScanEntry>,
        truncated: Boolean
    ): SafScanReport {
        val files = entries.filter { !it.isDirectory }
        val duplicates = files
            .groupBy { it.name.lowercase(Locale.ROOT) to it.sizeBytes }
            .values.filter { it.size > 1 }
            .flatMap { it.drop(1) }
        return SafScanReport(
            rootName = rootName,
            totalEntries = entries.size,
            emptyFolders = entries
                .filter { it.isDirectory && it.childCount == 0 }
                .map { it.name },
            largeFiles = files.filter { it.sizeBytes >= LARGE_THRESHOLD_BYTES },
            temporaryFiles = files.filter {
                it.name.substringAfterLast('.', "")
                    .lowercase(Locale.ROOT) in TEMP_EXTENSIONS
            },
            duplicateFiles = duplicates,
            truncated = truncated
        )
    }

    /** مسح فعلي عبر DocumentsContract بلا أي كتابة. */
    fun scan(context: Context, treeUri: Uri): SafScanReport {
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val entries = mutableListOf<SafScanEntry>()
        var truncated = false
        var rootName = "المجلد المختار"

        fun queryChildren(docId: String): List<Triple<String, SafScanEntry, Boolean>> {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri, docId
            )
            val result = mutableListOf<Triple<String, SafScanEntry, Boolean>>()
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2)
                    val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    result += Triple(
                        id,
                        SafScanEntry(name, isDir, if (isDir) 0L else size),
                        isDir
                    )
                }
            }
            return result
        }

        runCatching {
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            resolver.query(
                rootUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.let { rootName = it }
                }
            }
        }

        fun walk(docId: String, depth: Int) {
            if (depth > MAX_DEPTH) {
                truncated = true
                return
            }
            val children = runCatching { queryChildren(docId) }
                .getOrDefault(emptyList())
            for ((childId, entry, isDir) in children) {
                if (entries.size >= MAX_ENTRIES) {
                    truncated = true
                    return
                }
                if (isDir) {
                    val childCount = runCatching { queryChildren(childId).size }
                        .getOrDefault(-1)
                    entries += entry.copy(childCount = childCount)
                    walk(childId, depth + 1)
                } else {
                    entries += entry
                }
            }
        }
        walk(rootDocId, 0)
        return classify(rootName, entries, truncated)
    }
}
