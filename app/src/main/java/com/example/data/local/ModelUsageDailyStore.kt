package com.example.data.local

import com.example.data.ai.DailyUsageRecord
import com.example.data.ai.ModelCallPurpose
import com.example.data.ai.ModelTokenUsage
import com.example.data.ai.ModelUsageDaily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * كاتب التجميع اليومي الدائم (1.0.56).
 *
 * كل نداء منطقي يصل هنا مرة واحدة عبر مستمع ModelUsageCounter.
 * الكتابة قراءة-تعديل-كتابة على صف اليوم تحت Mutex (لا UPSERT:
 * صيغته تتطلب SQLite 3.24/Android 9 فأعلى وminSdk 24 أقدم)،
 * وعلى نطاق IO خاص — لا كتابة على الخيط الرئيسي أبدًا، وأي فشل
 * يُبتلع حتى لا يكسر العملية التي سجّلت النداء (نفس مبدأ سجل
 * الإجراءات). عند كل كتابة تُحذف صفوف أقدم من نافذة الاحتفاظ
 * (٣٠ يومًا) فلا ينمو الجدول بلا حد.
 */
class ModelUsageDailyStore(
    private val dao: ModelUsageDailyDao,
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val timeZone: java.util.TimeZone =
        java.util.TimeZone.getDefault()
) {
    private val mutex = Mutex()

    /** تسجيل نداء واحد دون حجب المستدعي (يُطلق على IO). */
    fun record(
        purpose: ModelCallPurpose,
        usedFallback: Boolean,
        tokens: ModelTokenUsage?
    ) {
        scope.launch { recordNow(purpose, usedFallback, tokens) }
    }

    /** التسجيل نفسه معلّقًا — للاختبارات ولمن يريد الانتظار. */
    suspend fun recordNow(
        purpose: ModelCallPurpose,
        usedFallback: Boolean,
        tokens: ModelTokenUsage?
    ) {
        runCatching {
            mutex.withLock {
                val now = nowMs()
                val dayStart = ModelUsageDaily.dayStartMs(now, timeZone)
                val current = dao.getDay(dayStart)?.toRecord()
                    ?: DailyUsageRecord(dayStartMs = dayStart)
                dao.upsertDay(
                    ModelUsageDailyEntity.fromRecord(
                        current.plusCall(purpose, usedFallback, tokens)
                    )
                )
                dao.deleteBefore(ModelUsageDaily.retentionCutoffMs(now, timeZone))
            }
        }
    }

    /** صفوف آخر [days] أيام (الأقدم أولًا) لشاشة الاستهلاك. */
    suspend fun loadLastDays(days: Int): List<DailyUsageRecord> =
        runCatching {
            val since = com.example.data.ai.UsageStats.windowStartMs(
                nowMs(), days.coerceAtLeast(1), timeZone
            )
            dao.getSince(since).map { it.toRecord() }
        }.getOrDefault(emptyList())
}
