package com.example.game

import androidx.core.content.edit

import android.content.Context
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * لعب-3/4 — ذاكرة لعبة متعلَّمة + استراتيجيات أنواع + أوامر تسليم.
 * منطق نقي (ترميز/دمج/كشف نوع/تحليل أوامر) قابل للاختبار،
 * والحفظ في SharedPreferences خفيف بلا حجب خيط رئيسي (apply).
 */

enum class GameGenre(val titleAr: String) {
    MATCH3("مطابقة ثلاثية"),
    IDLE_CLICKER("خاملة/نقر وترقية"),
    PUZZLE("ألغاز"),
    UNKNOWN("غير مصنّفة بعد")
}

object GameGenreStrategy {
    private val MATCH3 = listOf("match", "مطابقة", "ثلاثية", "candy", "حلوى", "جواهر", "gems", "jewel", "bubble", "فقاعات", "merge", "دمج")
    private val IDLE = listOf("idle", "clicker", "خاملة", "نقر", "tycoon", "مليونير", "incremental", "ترقية", "upgrade")
    private val PUZZLE = listOf("puzzle", "ألغاز", "لغز", "sudoku", "سودوكو", "كلمات", "word", "شطرنج", "chess", "منطق")

    fun detect(label: String, packageName: String, visibleTexts: List<String>, goalAr: String): GameGenre {
        val hay = (label + " " + packageName + " " + goalAr + " " + visibleTexts.joinToString(" ")).lowercase()
        fun hits(words: List<String>) = words.count { hay.contains(it.lowercase()) }
        val scores = listOf(
            GameGenre.MATCH3 to hits(MATCH3),
            GameGenre.IDLE_CLICKER to hits(IDLE),
            GameGenre.PUZZLE to hits(PUZZLE)
        )
        val best = scores.maxByOrNull { it.second } ?: return GameGenre.UNKNOWN
        return if (best.second > 0) best.first else GameGenre.UNKNOWN
    }

    /** استراتيجية نوع تُحقن في قرار كل خطوة — داخل حدود صفر صرف دائمًا. */
    fun strategyAr(genre: GameGenre): String = when (genre) {
        GameGenre.MATCH3 ->
            "استراتيجية مطابقة: ابحث أولًا عن حركة تصنع 4 أو 5 (أقوى)، ثم ثلاثية قرب الهدف/العوائق، " +
            "وفضّل الحركات أسفل اللوحة لتسلسل أكبر. سحبة واحدة مدروسة خير من نقرات عشوائية. " +
            "لا تستخدم معزّزات (boosters) ولا حركات إضافية مدفوعة أبدًا؛ عند نفاد الحركات توقف وبلّغ."
        GameGenre.IDLE_CLICKER ->
            "استراتيجية خاملة: انقر منطقة الكسب الرئيسية بإيقاع هادئ، واجمع المكافآت المجانية الظاهرة فقط. " +
            "الترقيات بعملة اللعب العادية فقط إن كانت رخيصة وواضحة الأثر، ولا تشترِ عملة مميزة ولا تضاعف بمشاهدة إعلان إلا بطلب علي. " +
            "لا تفتح عروضًا ولا صناديق مدفوعة."
        GameGenre.PUZZLE ->
            "استراتيجية ألغاز: فكّر قبل اللمس — اقرأ الهدف والقيود (حركات/وقت) من الشاشة، جرّب الحل الأبسط، " +
            "وتجنّب التلميحات المدفوعة. إن علقت حركتين بلا تقدّم غيّر الفرضية أو توقف واشرح أين علقت بدل التخمين المتكرر."
        GameGenre.UNKNOWN ->
            "استراتيجية عامة: استكشف القوائم بحذر، حركة واحدة ثم تحقق، وتعلّم مواضع الأزرار مما ينجح فعلًا. " +
            "لا صرف ولا شراء ولا تنافسي."
    }
}

/** ذاكرة متعلمة للعبة واحدة — ما ثبت على الشاشة فقط، لا معرفة مخترعة. */
data class LearnedGameMemory(
    val packageName: String,
    val label: String = "",
    val genre: GameGenre = GameGenre.UNKNOWN,
    val sessions: Int = 0,
    val totalActions: Int = 0,
    /** زر/عنصر تحكم نجح النقر عليه ← عدد مرات النجاح. */
    val controls: Map<String, Int> = emptyMap(),
    /** نمط حركة نجح (فعل+وصف قصير) ← عدد مرات النجاح. */
    val worked: Map<String, Int> = emptyMap(),
    /** مقاطعات شوهدت ← عدد مراتها. */
    val interruptions: Map<String, Int> = emptyMap(),
    val lastGoalAr: String = "",
    val lastStopReasonAr: String = "",
    val updatedAtMs: Long = 0L
) {
    fun summaryAr(): String {
        if (sessions == 0) return "لا ذاكرة سابقة لهذه اللعبة — هذه أول جلسة موثقة."
        return buildString {
            append("من ذاكرتي المتعلمة على الشاشة: $sessions جلسة سابقة و$totalActions حركة")
            if (genre != GameGenre.UNKNOWN) append("، نوعها ${genre.titleAr}")
            append(".")
            if (controls.isNotEmpty()) {
                append(" أزرار نجحت معي: ")
                append(controls.entries.sortedByDescending { it.value }.take(6)
                    .joinToString("، ") { "«${it.key}»×${it.value}" })
                append(".")
            }
            if (interruptions.isNotEmpty()) {
                append(" مقاطعات رأيتها قبلًا: ")
                append(interruptions.entries.sortedByDescending { it.value }.take(4)
                    .joinToString("، ") { "${it.key}×${it.value}" })
                append(".")
            }
            if (lastStopReasonAr.isNotBlank()) append(" آخر توقف: $lastStopReasonAr")
        }
    }

    /** سياق قرار مضغوط يُحقن في موجّه كل خطوة. */
    fun promptContextAr(): String {
        if (sessions == 0) return ""
        return buildString {
            appendLine("ذاكرة متعلمة لهذه اللعبة ($sessions جلسة):")
            if (controls.isNotEmpty()) appendLine("- أزرار ثبت نجاحها: " +
                controls.entries.sortedByDescending { it.value }.take(8).joinToString("، ") { it.key })
            if (worked.isNotEmpty()) appendLine("- حركات نجحت: " +
                worked.entries.sortedByDescending { it.value }.take(6).joinToString("، ") { it.key })
            if (interruptions.isNotEmpty()) appendLine("- مقاطعات متوقعة: " +
                interruptions.keys.take(5).joinToString("، "))
        }.trim()
    }

    fun mergedWithSession(
        genreNow: GameGenre,
        actions: Int,
        controlsNow: Map<String, Int>,
        workedNow: Map<String, Int>,
        interruptionsNow: Map<String, Int>,
        goalAr: String,
        stopReasonAr: String,
        nowMs: Long
    ): LearnedGameMemory {
        fun merge(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> =
            (a.keys + b.keys).associateWith { (a[it] ?: 0) + (b[it] ?: 0) }
                .entries.sortedByDescending { it.value }.take(24).associate { it.key to it.value }
        return copy(
            genre = if (genreNow != GameGenre.UNKNOWN) genreNow else genre,
            sessions = sessions + 1,
            totalActions = totalActions + actions,
            controls = merge(controls, controlsNow),
            worked = merge(worked, workedNow),
            interruptions = merge(interruptions, interruptionsNow),
            lastGoalAr = goalAr.take(160),
            lastStopReasonAr = stopReasonAr.take(200),
            updatedAtMs = nowMs
        )
    }

    fun encode(): String {
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        fun map(m: Map<String, Int>) = m.entries.joinToString(";") { "${e(it.key)}=${it.value}" }
        return listOf(
            e(packageName), e(label), genre.name, sessions.toString(), totalActions.toString(),
            map(controls), map(worked), map(interruptions),
            e(lastGoalAr), e(lastStopReasonAr), updatedAtMs.toString()
        ).joinToString("\t")
    }

    companion object {
        fun decode(raw: String): LearnedGameMemory? = runCatching {
            val p = raw.split("\t")
            if (p.size < 11) return null
            fun d(s: String) = URLDecoder.decode(s, "UTF-8")
            fun map(s: String): Map<String, Int> =
                if (s.isBlank()) emptyMap() else s.split(";").mapNotNull { part ->
                    val kv = part.split("=", limit = 2)
                    if (kv.size == 2) d(kv[0]) to (kv[1].toIntOrNull() ?: 0) else null
                }.toMap()
            LearnedGameMemory(
                packageName = d(p[0]), label = d(p[1]),
                genre = runCatching { GameGenre.valueOf(p[2]) }.getOrDefault(GameGenre.UNKNOWN),
                sessions = p[3].toIntOrNull() ?: 0,
                totalActions = p[4].toIntOrNull() ?: 0,
                controls = map(p[5]), worked = map(p[6]), interruptions = map(p[7]),
                lastGoalAr = d(p[8]), lastStopReasonAr = d(p[9]),
                updatedAtMs = p[10].toLongOrNull() ?: 0L
            )
        }.getOrNull()
    }
}

class GameMemoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("learned_game_memory", Context.MODE_PRIVATE)

    fun load(packageName: String, label: String = ""): LearnedGameMemory {
        if (packageName.isBlank()) return LearnedGameMemory(packageName, label)
        val raw = prefs.getString(packageName, null)
        val decoded = raw?.let { LearnedGameMemory.decode(it) }
        return decoded?.copy(label = label.ifBlank { decoded.label })
            ?: LearnedGameMemory(packageName, label)
    }

    fun save(memory: LearnedGameMemory) {
        if (memory.packageName.isBlank()) return
        prefs.edit {
            putString(memory.packageName, memory.encode())
        }
    }

    /**
     * 1.0.59: كل ذاكرات الألعاب المتعلمة لشاشة «ما تعلّمه
     * الوكيل» — الأحدث تحديثًا أولًا. قيم تالفة لا تُفكّ
     * تُتجاهل ولا تُعرض كذاكرة مخترعة.
     */
    fun listAll(): List<LearnedGameMemory> =
        prefs.all.values
            .filterIsInstance<String>()
            .mapNotNull { LearnedGameMemory.decode(it) }
            .filter { it.packageName.isNotBlank() }
            .sortedByDescending { it.updatedAtMs }

    /** حذف ذاكرة لعبة واحدة بطلب صريح من علي (شاشة الإدارة). */
    fun delete(packageName: String) {
        if (packageName.isBlank()) return
        prefs.edit {
            remove(packageName)
        }
    }

    /** مسح كل ذاكرات الألعاب — لا يُستدعى إلا بتأكيد صريح. */
    fun clearAll() {
        prefs.edit {
            clear()
        }
    }
}

/** أوامر تسليم صوتية/نصية أثناء اللعب — تحليل نقي قبل أي تخطيط. */
enum class PlayHandoverCommand { TAKE_OVER, RESUME, STOP }

object PlayHandoverCommands {
    private val TAKE_OVER = listOf(
        "انا العب", "أنا ألعب", "انا اكمل", "أنا أكمل", "سلمني", "سلّمني",
        "اعطيني التحكم", "أعطني التحكم", "توقف انت", "وقف انت", "دورك انتهى"
    )
    private val RESUME = listOf(
        "كمل انت", "كمّل أنت", "كمل لعب", "تابع اللعب", "ارجع العب",
        "استأنف", "استئناف الوكيل", "دورك", "العب انت", "العب أنت"
    )
    private val STOP = listOf(
        "اوقف اللعب", "أوقف اللعب", "انهي اللعب", "أنهِ اللعب", "خلاص وقف",
        "توقف تماما", "توقف تمامًا", "ايقاف اللعب", "إيقاف اللعب"
    )

    private fun normalize(s: String): String = s.trim().lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace(Regex("\\s+"), " ")

    fun parse(command: String): PlayHandoverCommand? {
        val n = normalize(command)
        if (n.isBlank() || n.length > 40) return null
        fun any(words: List<String>) = words.any { n.contains(normalize(it)) }
        return when {
            any(STOP) -> PlayHandoverCommand.STOP
            any(TAKE_OVER) -> PlayHandoverCommand.TAKE_OVER
            any(RESUME) -> PlayHandoverCommand.RESUME
            else -> null
        }
    }
}
