package com.example.hadith

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * وكيل الهاتف v1.0.29 (36): مخزن الصحيحين — قراءة محلية دون إنترنت.
 *
 * النمط منسوخ من FullSahihHadithRepository في مساعد المسلم (مرجع
 * قراءة فقط — لم يُعدَّل ملف مساعد المسلم): كتاب واحد في كل مرة،
 * Mutex يمنع التحميل المتزامن المكرر، وذاكرة مؤقتة لكتاب واحد.
 *
 * اختلافان مقصودان عن مساعد المسلم، لا تنسخهما منه حرفياً:
 * 1. أداة تغليف مساعد المسلم تخزّن الملف في الـ APK مفكوك الضغط
 *    باسم ‎.json؛ هنا الملف gzip حقيقي باسم ‎.json.gz.bin في
 *    assets/hadith/ مع noCompress("bin") في build.gradle.kts،
 *    فيُخزَّن في الـ APK كما هو بلا ضغط ثانٍ فوق ضغط gzip (امتداد
 *    ‎.gz وحده تعامله أدوات التغليف معاملة خاصة قد تفكّه/تغيّر
 *    اسمه). القارئ يكشف الضغط من البايتين السحريين (0x1f 0x8b)
 *    فيقبل الحالتين: مضغوطاً (كما في الشجرة) أو مفكوكاً.
 * 2. مساعد المسلم يستعمل kotlinx.serialization؛ وكيل الهاتف لا
 *    يعتمدها، فيُقرأ JSON بـ org.json (موجود في إطار أندرويد،
 *    ويستعمله AppReport.kt أصلاً) — بلا اعتماد جديد.
 *
 * النص يُؤخذ حرفياً من الملف: لا توليد، لا إعادة صياغة، لا اقتطاع
 * — الإسناد والمتن كما هما. مصفوفة الأحاديث في الملف مرتبة
 * بـ idInBook تصاعدياً (1..7277 / 1..7459 — تحقّقنا منه برمجياً)،
 * فيُقرأ الحديث من موضعه مباشرة، مع بحث خطي دفاعي إن خالف الصف
 * موضعه — لا يُرجَع حديث خطأ أبداً.
 */
object SahihHadithStore {

    private const val TAG = "SahihHadithStore"

    private val cacheMutex = Mutex()
    @Volatile private var cached: LoadedBook? = null

    private data class LoadedBook(
        val book: HadithBook,
        val chapters: Map<Int, String>,
        val hadiths: JSONArray
    )

    private fun assetFileName(book: HadithBook): String = when (book) {
        HadithBook.BUKHARI -> "sahih_bukhari.json.gz.bin"
        HadithBook.MUSLIM -> "sahih_muslim.json.gz.bin"
    }

    /**
     * حديث واحد برقم فهرسه. null إن تعذّر التحميل أو لم يوجد الرقم
     * (رقم خارج 1..N) — لا يُرجَع حديث آخر بدلاً منه أبداً.
     */
    suspend fun getHadith(context: Context, ref: HadithRef): HadithOfDay? =
        withContext(Dispatchers.IO) {
            val loaded = loadBook(context, ref.book) ?: return@withContext null
            val obj = hadithObjectAt(loaded.hadiths, ref.idInBook) ?: return@withContext null
            val chapterId = obj.optInt("chapterId", -1)
            HadithOfDay(
                book = ref.book,
                idInBook = ref.idInBook,
                chapterId = chapterId,
                chapterArabic = loaded.chapters[chapterId] ?: "",
                arabic = obj.optString("arabic", "")
            ).takeIf { it.arabic.isNotBlank() }
        }

    /** عدد أحاديث الكتاب كما في الملف (للتحقق لا للعرض). */
    suspend fun count(context: Context, book: HadithBook): Int =
        withContext(Dispatchers.IO) {
            loadBook(context, book)?.hadiths?.length() ?: 0
        }

    /** تفريغ الذاكرة المؤقتة (عند الحاجة للذاكرة). */
    suspend fun clearCache() {
        cacheMutex.withLock { cached = null }
    }

    private suspend fun loadBook(context: Context, book: HadithBook): LoadedBook? {
        cacheMutex.withLock {
            cached?.let { if (it.book == book) return it }
        }
        return try {
            val t0 = System.currentTimeMillis()
            val bytes = context.assets.open("hadith/${assetFileName(book)}").use { it.readBytes() }
            val text = String(maybeGunzip(bytes), Charsets.UTF_8)
            val root = JSONObject(text)
            val chapters = mutableMapOf<Int, String>()
            val chaptersArray = root.optJSONArray("chapters")
            if (chaptersArray != null) {
                for (i in 0 until chaptersArray.length()) {
                    val chapter = chaptersArray.optJSONObject(i) ?: continue
                    chapters[chapter.optInt("id", -1)] = chapter.optString("arabic", "")
                }
            }
            val hadiths = root.getJSONArray("hadiths")
            val loaded = LoadedBook(book, chapters, hadiths)
            Log.d(
                TAG,
                "Loaded ${assetFileName(book)}: ${hadiths.length()} hadiths, " +
                    "${chapters.size} chapters in ${System.currentTimeMillis() - t0}ms"
            )
            cacheMutex.withLock { cached = loaded }
            loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // لا يُبتلع الإلغاء.
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load ${assetFileName(book)}: ${e.message}")
            null
        }
    }

    /**
     * الصف في موضعه (idInBook - 1) إن حمل الرقم نفسه، وإلا بحث خطي
     * دفاعي في المصفوفة. null إن لم يوجد الرقم إطلاقاً.
     */
    private fun hadithObjectAt(hadiths: JSONArray, idInBook: Int): JSONObject? {
        val index = idInBook - 1
        if (index in 0 until hadiths.length()) {
            val atIndex = hadiths.optJSONObject(index)
            if (atIndex != null && atIndex.optInt("idInBook", -1) == idInBook) return atIndex
        }
        for (i in 0 until hadiths.length()) {
            val obj = hadiths.optJSONObject(i) ?: continue
            if (obj.optInt("idInBook", -1) == idInBook) return obj
        }
        return null
    }

    /**
     * فك الضغط إن كان مضغوطاً (بايتا gzip السحريان)، وإلا إرجاع
     * البايتات كما هي. داخلي ليُختبر في الحزمة.
     */
    internal fun maybeGunzip(bytes: ByteArray): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        }
        return bytes
    }
}
