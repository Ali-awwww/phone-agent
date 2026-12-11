package com.example.update

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.BuildConfig
import com.example.permissions.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppUpdateInfo(
    val latestVersion: String,
    val changelogLine: String,
    val apkUrl: String,
    val isUpdateAvailable: Boolean
)

sealed interface ManualUpdateStatus {
    data object Idle : ManualUpdateStatus
    data object Checking : ManualUpdateStatus
    data class UpToDate(val currentVersion: String) : ManualUpdateStatus
    data class UpdateAvailable(val info: AppUpdateInfo) : ManualUpdateStatus
    data class Error(val messageAr: String) : ManualUpdateStatus
}

class AppUpdateManager(private val context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _updateCardInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val updateCardInfo: StateFlow<AppUpdateInfo?> = _updateCardInfo.asStateFlow()

    private val _isCardDismissedThisSession = MutableStateFlow(false)
    val isCardDismissedThisSession: StateFlow<Boolean> = _isCardDismissedThisSession.asStateFlow()

    private val _manualStatus = MutableStateFlow<ManualUpdateStatus>(ManualUpdateStatus.Idle)
    val manualStatus: StateFlow<ManualUpdateStatus> = _manualStatus.asStateFlow()

    fun dismissCardForSession() {
        _isCardDismissedThisSession.value = true
    }

    fun muteForToday() {
        val today = getTodayDateString()
        prefs.edit {
            putString(KEY_MUTED_DATE, today)
        }
        _isCardDismissedThisSession.value = true
        _updateCardInfo.value = null
    }

    fun isMutedForToday(): Boolean {
        val muted = prefs.getString(KEY_MUTED_DATE, null)
        return muted == getTodayDateString()
    }

    private fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun hasCheckedToday(): Boolean {
        val lastChecked = prefs.getString(KEY_LAST_CHECK_DATE, null)
        return lastChecked == getTodayDateString()
    }

    private fun recordCheckToday() {
        prefs.edit {
            putString(KEY_LAST_CHECK_DATE, getTodayDateString())
        }
    }

    /**
     * الفحص الصامت عند فتح التطبيق (وفي الليل عبر N3).
     *
     * يعيد `true` فقط إن اكتمل الفحص فعلاً (جلب + تحليل ناجحان، أو
     * نتيجة مخزنة من فحص سابق اليوم)؛ ويعيد `false` عند أي فشل
     * (بلا شبكة، رد غير 200، حمولة تالفة) أو عند كتم البطاقة اليوم.
     * الفشل لا يُسجَّل أبداً «لا يوجد تحديث»: لا تُمسّ البطاقة ولا
     * التخزين المؤقت، ولا يُسجَّل اليوم كمفحوص (فيُعاد الفحص غداً
     * أو عند الفتح التالي) — إصلاح F2 في جولة إصلاح v1.0.22.
     */
    suspend fun checkSilentOnStartup(): Boolean = withContext(Dispatchers.IO) {
        try {
            if (isMutedForToday()) {
                Log.d(TAG, "Update card muted for today.")
                return@withContext false
            }
            if (hasCheckedToday()) {
                Log.d(TAG, "Update already checked today, loading cached if present.")
                val cachedVersion = prefs.getString(KEY_CACHED_UPDATE_VERSION, null)
                val cachedChangelog = prefs.getString(KEY_CACHED_UPDATE_CHANGELOG, "") ?: ""
                val cachedApkUrl = prefs.getString(KEY_CACHED_UPDATE_APK_URL, "") ?: ""
                if (!cachedVersion.isNullOrBlank() && isNewerVersion(cachedVersion, CURRENT_VERSION)) {
                    _updateCardInfo.value = AppUpdateInfo(
                        latestVersion = cachedVersion,
                        changelogLine = cachedChangelog,
                        apkUrl = cachedApkUrl.ifBlank { PermissionHelper.OUR_APPS_SHOWCASE_URL },
                        isUpdateAvailable = true
                    )
                }
                return@withContext true
            }

            val result = queryShowcaseApi()
            if (result == null) {
                // فشل الجلب أو التحليل (أو غياب التطبيق من الحمولة):
                // ليس «لا يوجد تحديث» — لا يُسجَّل اليوم كمفحوص.
                Log.w(TAG, "Silent update check failed — no result from showcase API")
                return@withContext false
            }
            recordCheckToday()
            if (result.isUpdateAvailable) {
                prefs.edit {
                    putString(KEY_CACHED_UPDATE_VERSION, result.latestVersion)
                    putString(KEY_CACHED_UPDATE_CHANGELOG, result.changelogLine)
                    putString(KEY_CACHED_UPDATE_APK_URL, result.apkUrl)
                }

                if (!isMutedForToday()) {
                    _updateCardInfo.value = result
                }
            } else {
                prefs.edit {
                    remove(KEY_CACHED_UPDATE_VERSION)
                    remove(KEY_CACHED_UPDATE_CHANGELOG)
                    remove(KEY_CACHED_UPDATE_APK_URL)
                }
                _updateCardInfo.value = null
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Silent update check failed: ${e.message}")
            false
        }
    }

    suspend fun checkForUpdatesManually() = withContext(Dispatchers.IO) {
        _manualStatus.value = ManualUpdateStatus.Checking
        try {
            val result = queryShowcaseApi()
            if (result == null) {
                _manualStatus.value = ManualUpdateStatus.Error("الاتصال بطيء جداً — جرّب لاحقاً.")
            } else {
                // الفشل فقط لا يُسجَّل اليوم كمفحوص (وإلا حُجب الفحص
                // الصامت بقية اليوم رغم أنه لم يكتمل).
                recordCheckToday()
                if (result.isUpdateAvailable) {
                    _manualStatus.value = ManualUpdateStatus.UpdateAvailable(result)
                    // v1.0.26 (97 — mirror of item 77, opposite direction):
                    // write the cache exactly as the silent path does
                    // (:120-130). Until now the manual check recorded today
                    // as checked WITHOUT storing anything, so a restart
                    // hid a confirmed update card until tomorrow (the
                    // cached path :98-113 reads an empty store while
                    // hasCheckedToday() is true). The card itself is still
                    // shown only when not muted, as in the silent path.
                    prefs.edit {
                        putString(KEY_CACHED_UPDATE_VERSION, result.latestVersion)
                        putString(KEY_CACHED_UPDATE_CHANGELOG, result.changelogLine)
                        putString(KEY_CACHED_UPDATE_APK_URL, result.apkUrl)
                    }
                    if (!isMutedForToday()) {
                        _updateCardInfo.value = result
                    }
                } else {
                    _manualStatus.value = ManualUpdateStatus.UpToDate(CURRENT_VERSION)
                    // v1.0.25 (item 77): clear the cached update exactly as
                    // the silent path does on "no update" (:131-136) — else
                    // a stale cached version keeps showing its card via the
                    // cached path (:98-113) even after a manual "up to date"
                    // (same false-card class as item 1, needs a showcase
                    // tag rollback to trigger — rare, but the same bug).
                    prefs.edit {
                        remove(KEY_CACHED_UPDATE_VERSION)
                        remove(KEY_CACHED_UPDATE_CHANGELOG)
                        remove(KEY_CACHED_UPDATE_APK_URL)
                    }
                    _updateCardInfo.value = null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Manual update check failed", e)
            _manualStatus.value = ManualUpdateStatus.Error("الاتصال بطيء جداً — جرّب لاحقاً.")
        }
    }

    // v1.0.29 (149 — LIVE defect on Ali's phone): the old check fetched
    // /api/latest (24KB, every app) with a 30s timeout and no retry, so on
    // 2G+VPN it timed out and the user saw a message blaming his internet.
    // Now: the small per-app endpoint first (/api/releases?repo=phone-agent
    // &limit=1 — one release, ~2KB, verified live 2026-12-04), 75s timeout,
    // ONE retry on the primary, then /api/latest as fallback. A failure is
    // reported honestly («الاتصال بطيء جداً — جرّب لاحقاً») — it never
    // claims «no update» and never blames the user's connection.
    private fun queryShowcaseApi(): AppUpdateInfo? {
        // Primary (small endpoint): attempt 1 + one retry on NETWORK
        // failure only. A parsed-but-empty response falls through to the
        // fallback at once — retrying the same endpoint cannot help it.
        repeat(2) { attempt ->
            val body = fetchJson(RELEASES_API_URL)
            if (body == null) {
                Log.w(TAG, "Releases endpoint attempt ${attempt + 1} failed")
            } else {
                val parsed = try {
                    parseReleasesResponse(body)
                } catch (e: Exception) {
                    Log.w(TAG, "Releases response unparsable, falling back to /api/latest", e)
                    null
                }
                if (parsed != null) return parsed
                Log.w(TAG, "Releases response had no phone-agent entry, falling back to /api/latest")
                return fetchLatestFallback()
            }
        }
        return fetchLatestFallback()
    }

    private fun fetchLatestFallback(): AppUpdateInfo? {
        val body = fetchJson(API_URL) ?: return null
        return try {
            parseShowcaseResponse(body)
        } catch (e: Exception) {
            Log.w(TAG, "Latest response unparsable", e)
            null
        }
    }

    /** One GET with the 75s timeout; the body on HTTP 200, null otherwise. */
    private fun fetchJson(urlString: String): String? {
        val url = URL(urlString)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "PhoneAgent-Android/$CURRENT_VERSION")
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                Log.w(TAG, "API $urlString returned response code: $responseCode")
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "API $urlString failed: ${e.message}")
            null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        val CURRENT_VERSION: String get() = BuildConfig.VERSION_NAME
        const val API_URL: String = "https://apps-showcase.pages.dev/api/latest"
        // v1.0.29 (149): small per-app endpoint (one release, ~2KB) — tried
        // first; API_URL above is the fallback only.
        const val RELEASES_API_URL: String =
            "https://apps-showcase.pages.dev/api/releases?repo=phone-agent&limit=1"
        const val TIMEOUT_MS: Int = 75_000 // 75 seconds (was 30s)

        const val PREFS_NAME = "wakeel_update_preferences"
        const val KEY_LAST_CHECK_DATE = "last_update_check_date"
        const val KEY_MUTED_DATE = "muted_update_date"
        const val KEY_CACHED_UPDATE_VERSION = "cached_update_version"
        const val KEY_CACHED_UPDATE_CHANGELOG = "cached_update_changelog"
        const val KEY_CACHED_UPDATE_APK_URL = "cached_update_apk_url"

        private const val TAG = "AppUpdateManager"

        /**
         * يحلّل ردّ `/api/releases?repo=phone-agent&limit=1` — دالة خالصة
         * (في companion لتُختبر بلا Context)؛ يرمي JSONException على
         * الحمولة التالفة، ويعيد null إن كانت الحمولة سليمة لكن بلا
         * إدخال (مصفوفة `releases` فارغة). شكل الردّ موثّق بالفحص الحيّ
         * 2026-12-04: `{ok, repo, source, limit, page, totalReleases,
         * hasMore, releases:[{tag, apkUrl, body, ...}]}` — يُقرأ العنصر
         * الأول فقط.
         */
        fun parseReleasesResponse(jsonString: String): AppUpdateInfo? {
            val root = JSONObject(jsonString)
            val releases = root.optJSONArray("releases") ?: return null
            val item = releases.optJSONObject(0) ?: return null
            val tag = item.optString("tag")
            if (tag.isBlank()) return null
            val apkUrl = item.optString("apkUrl").ifBlank {
                PermissionHelper.OUR_APPS_SHOWCASE_URL
            }
            val body = item.optString("body")
            val changelogLine = extractFirstChangelogLine(body)
            val isNewer = isNewerVersion(tag, CURRENT_VERSION)
            return AppUpdateInfo(
                latestVersion = tag,
                changelogLine = changelogLine,
                apkUrl = apkUrl,
                isUpdateAvailable = isNewer
            )
        }

        /**
         * يحلّل ردّ `/api/latest` — دالة خالصة (في companion لتُختبر
         * بلا Context)؛ يرمي JSONException على الحمولة التالفة، ويعيد
         * null إن كانت الحمولة سليمة لكن بلا إدخال لـ Agent ai.
         *
         * إصلاح B1 في جولة إصلاح v1.0.22: الردّ كائن JSON
         * `{ok, source, ..., apps:[...]}` لا مصفوفة — وكان
         * `new JSONArray(...)` يرمي JSONException على كل فحص، فيبتلعه
         * الفحص الصامت ويُبلَّغ «لا يوجد تحديث» كذباً. يُقرأ الآن
         * `apps[]` من الكائن ويُطابَق `repo == "phone-agent"`
         * (أو الاسم «Agent ai» — أو «وكيل الهاتف» قبل إعادة التسمية
         * في 1.0.82 إن تأخر المعرض — احتياطاً).
         */
        fun parseShowcaseResponse(jsonString: String): AppUpdateInfo? {
            val root = JSONObject(jsonString)
            val apps = root.optJSONArray("apps") ?: return null
            for (i in 0 until apps.length()) {
                val item = apps.optJSONObject(i) ?: continue
                val repo = item.optString("repo")
                val name = item.optString("name")
                if (repo == "phone-agent" || name == "Agent ai" || name == "وكيل الهاتف") {
                    val tag = item.optString("tag")
                    val apkUrl = item.optString("apkUrl").ifBlank {
                        PermissionHelper.OUR_APPS_SHOWCASE_URL
                    }
                    val body = item.optString("body")
                    val changelogLine = extractFirstChangelogLine(body)
                    val isNewer = isNewerVersion(tag, CURRENT_VERSION)
                    return AppUpdateInfo(
                        latestVersion = tag,
                        changelogLine = changelogLine,
                        apkUrl = apkUrl,
                        isUpdateAvailable = isNewer
                    )
                }
            }
            return null
        }

        fun extractFirstChangelogLine(body: String): String {
            val lines = body.lines()
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isBlank()) continue
                if (trimmed.startsWith("#")) continue
                if (trimmed.startsWith("للتثبيت") || trimmed.startsWith("البصمة") || trimmed.startsWith("- SHA")) continue
                val cleaned = trimmed.removePrefix("-").removePrefix("*").removePrefix("•").trim()
                if (cleaned.isNotBlank()) {
                    return if (cleaned.length > 90) cleaned.take(87) + "..." else cleaned
                }
            }
            return "تحسينات عامة وإصلاحات في الأداء."
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            val cleanRemote = remoteVersion.trim().removePrefix("v").removePrefix("V")
                .substringBefore("+").substringBefore("-")
            val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V")
                .substringBefore("+").substringBefore("-")

            val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }
            val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }
    }
}

