package com.example.executor

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 1.1.5: سجل تشغيلات مجدولة صادق (آخر 20): انطلق فعلًا، أو حُجب
 * (إذن إشعارات)، أو تأجل فائتًا وعُرض متأخرًا. عناوين علي على جهازه
 * فقط، يُحذف مع «حذف كل بياناتي» ولا يدخل النسخة الاحتياطية.
 */
enum class ScheduledRunOutcome(val labelAr: String) {
    FIRED("انطلق"),
    BLOCKED_NO_PERMISSION("حُجب — إذن الإشعارات غير ممنوح"),
    DEFERRED_MISSED("تأجل — فات وقته وعُرض متأخرًا")
}

data class ScheduledRunEntry(
    val atMillis: Long,
    val title: String,
    val outcome: ScheduledRunOutcome
) {
    fun lineAr(): String =
        "«$title» — ${outcome.labelAr} · ${ScheduledTaskPolicy.dayLabelAr(atMillis, System.currentTimeMillis())} " +
            ScheduledTaskPolicy.timeLabelAr(atMillis)
}

class ScheduledRunLogStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(read())
    val entriesFlow: StateFlow<List<ScheduledRunEntry>> = _entries.asStateFlow()

    fun record(title: String, outcome: ScheduledRunOutcome, atMillis: Long = System.currentTimeMillis()) {
        val clean = title.removePrefix("تذكير فائت: ").removePrefix("تذكير: ")
            .removePrefix("منبه: ").trim().take(80)
        if (clean.isBlank()) return
        val next = (listOf(ScheduledRunEntry(atMillis, clean, outcome)) + read()).take(MAX_ENTRIES)
        val arr = JSONArray()
        next.forEach {
            arr.put(JSONObject().apply {
                put("at", it.atMillis); put("title", it.title); put("outcome", it.outcome.name)
            })
        }
        prefs.edit { putString(KEY_ENTRIES, arr.toString()) }
        _entries.value = next
    }

    private fun read(): List<ScheduledRunEntry> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_ENTRIES, "[]") ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val outcome = ScheduledRunOutcome.entries
                    .firstOrNull { it.name == o.optString("outcome") } ?: continue
                add(ScheduledRunEntry(o.optLong("at"), o.optString("title"), outcome))
            }
        }
    }.getOrDefault(emptyList())

    companion object {
        const val PREFS_NAME = "wakeel_scheduled_run_log"
        private const val KEY_ENTRIES = "entries"
        const val MAX_ENTRIES = 20
    }
}
