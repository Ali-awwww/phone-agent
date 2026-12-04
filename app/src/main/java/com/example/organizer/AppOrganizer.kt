package com.example.organizer

import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.data.ai.GeminiRepository
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.AppOrganizationDao
import com.example.data.local.AppOrganizationEntity
import com.example.model.AppFolder
import com.example.service.ScreenStateBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap? = null,
    val folder: AppFolder = AppFolder.TOOLS,
    val isHidden: Boolean = false,
    val lastUsedMs: Long = 0L,
    val isUnused: Boolean = false,
    val lastSummary: String? = null
)

private data class CachedAppPackage(
    val packageName: String,
    val label: String,
    val heuristicFolder: AppFolder,
    val lastUsedMs: Long,
    val isUnused: Boolean
)

class AppOrganizer(
    private val context: Context,
    private val appOrganizationDao: AppOrganizationDao,
    private val actionLogRepository: ActionLogRepository,
    private val geminiRepository: GeminiRepository,
    private val privacyPreferences: com.example.security.PrivacyPreferences? = null,
    // v1.0.29 (133): shared usage counter callback — same instance as
    // AppContainer's (see CommandExecutor). Optional + trailing.
    private val onModelRouteUsed: ((com.example.data.ai.ModelResponseMetadata<*>) -> Unit)? = null
) {
    companion object {
        private val iconCache = LruCache<String, ImageBitmap>(256)

        fun getCachedIcon(packageName: String): ImageBitmap? = iconCache.get(packageName)

        fun createLaunchIntent(context: Context, packageName: String): Intent? {
            val pm = context.packageManager
            pm.getLaunchIntentForPackage(packageName)?.let { intent ->
                return intent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            val queryIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(packageName)
            }
            val match = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                ).firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, PackageManager.MATCH_ALL).firstOrNull()
            }
            if (match?.activityInfo != null) {
                return Intent.makeMainActivity(ComponentName(match.activityInfo.packageName, match.activityInfo.name))
                    .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }

            val mainIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            val fallbackMatch = pm.queryIntentActivities(mainIntent, 0).firstOrNull {
                it.activityInfo?.packageName == packageName
            }
            if (fallbackMatch?.activityInfo != null) {
                return Intent.makeMainActivity(ComponentName(fallbackMatch.activityInfo.packageName, fallbackMatch.activityInfo.name))
                    .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }

            return null
        }
    }

    private val packageCacheMutex = Mutex()
    private val cachedPackagesFlow = MutableStateFlow<List<CachedAppPackage>?>(null)

    @Volatile
    private var seededOnce: Boolean = false

    val organizationsFlow: Flow<List<AppOrganizationEntity>> =
        appOrganizationDao.observeAllOrganizations()

    /**
     * يُستعلم عن PackageManager وتُفكّ الأيقونات مرة واحدة في الخلفية، ثم عند أي تغيير في قاعدة البيانات
     * يُعاد ربط المجلد/الإخفاء/الملخص في الذاكرة فقط دون إعادة الاستعلام أو فك تشفير الأيقونات.
     */
    val installedAppsFlow: Flow<List<InstalledAppInfo>> = combine(
        flow {
            ensurePackagesQueried(forceRefresh = false)
            cachedPackagesFlow.collect { list ->
                if (list != null) emit(list)
            }
        },
        organizationsFlow
    ) { rawPackages, orgList ->
        val savedOrganizations = orgList.associateBy { it.packageName }
        mapPackagesWithOrganizations(rawPackages, savedOrganizations)
    }

    suspend fun seedInitialOrganizationsOnce() = withContext(Dispatchers.IO) {
        if (seededOnce) return@withContext
        val rawPackages = ensurePackagesQueried(forceRefresh = false)
        val savedOrganizations = organizationsFlow.first().associateBy { it.packageName }
        val missing = rawPackages.filter { !savedOrganizations.containsKey(it.packageName) }
        if (missing.isNotEmpty()) {
            appOrganizationDao.upsertAll(
                missing.map {
                    AppOrganizationEntity(
                        packageName = it.packageName,
                        folderKey = it.heuristicFolder.name,
                        isHidden = false
                    )
                }
            )
        }
        seededOnce = true
    }

    suspend fun refreshInstalledPackagesCache(): List<InstalledAppInfo> {
        val rawPackages = ensurePackagesQueried(forceRefresh = true)
        val savedOrganizations = organizationsFlow.first().associateBy { it.packageName }
        return mapPackagesWithOrganizations(rawPackages, savedOrganizations)
    }

    suspend fun loadInstalledApps(
        savedOrganizations: Map<String, AppOrganizationEntity>,
        forceRefresh: Boolean = false
    ): List<InstalledAppInfo> {
        val rawPackages = ensurePackagesQueried(forceRefresh = forceRefresh)
        return mapPackagesWithOrganizations(rawPackages, savedOrganizations)
    }

    private suspend fun ensurePackagesQueried(forceRefresh: Boolean): List<CachedAppPackage> =
        withContext(Dispatchers.IO) {
            cachedPackagesFlow.value?.takeIf { !forceRefresh }?.let { return@withContext it }
            packageCacheMutex.withLock {
                cachedPackagesFlow.value?.takeIf { !forceRefresh }?.let { return@withLock it }
                val queried = queryPackagesAndDecodeIconsLocked(forceRefreshIcons = forceRefresh)
                cachedPackagesFlow.value = queried
                queried
            }
        }

    private fun queryPackagesAndDecodeIconsLocked(forceRefreshIcons: Boolean): List<CachedAppPackage> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }

        val usageMap = queryRecentUsageMap()
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L

        val seenPackages = HashSet<String>()
        val result = mutableListOf<CachedAppPackage>()

        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seenPackages.add(pkg)) continue

            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            if (forceRefreshIcons || iconCache.get(pkg) == null) {
                val decoded = runCatching {
                    info.loadIcon(pm)?.toBitmap(96, 96)?.asImageBitmap()
                }.getOrNull()
                if (decoded != null) {
                    iconCache.put(pkg, decoded)
                }
            }

            val lastUsed = usageMap[pkg] ?: 0L
            val isUnused = usageMap.isNotEmpty() && lastUsed < thirtyDaysAgo
            result.add(
                CachedAppPackage(
                    packageName = pkg,
                    label = label,
                    heuristicFolder = guessFolderHeuristic(pkg, label),
                    lastUsedMs = lastUsed,
                    isUnused = isUnused
                )
            )
        }

        return result.sortedBy { it.label }
    }

    private fun mapPackagesWithOrganizations(
        rawPackages: List<CachedAppPackage>,
        savedOrganizations: Map<String, AppOrganizationEntity>
    ): List<InstalledAppInfo> {
        return rawPackages.map { raw ->
            val saved = savedOrganizations[raw.packageName]
            val folder = if (saved != null) {
                AppFolder.fromKey(saved.folderKey)
            } else {
                raw.heuristicFolder
            }
            InstalledAppInfo(
                packageName = raw.packageName,
                label = raw.label,
                icon = iconCache.get(raw.packageName),
                folder = folder,
                isHidden = saved?.isHidden ?: false,
                lastUsedMs = raw.lastUsedMs,
                isUnused = raw.isUnused,
                lastSummary = saved?.lastSummary
            )
        }
    }

    suspend fun autoCategorizeWithGemini(apps: List<InstalledAppInfo>) {
        val pairs = apps.map { it.packageName to it.label }
        val mapping = geminiRepository.categorizeApps(pairs)
        if (mapping.isNotEmpty()) {
            val entities = apps.mapNotNull { app ->
                val folderKey = mapping[app.packageName] ?: return@mapNotNull null
                AppOrganizationEntity(
                    packageName = app.packageName,
                    folderKey = folderKey,
                    isHidden = app.isHidden,
                    lastSummary = app.lastSummary
                )
            }
            appOrganizationDao.upsertAll(entities)
            actionLogRepository.logAction(
                title = "تصنيف التطبيقات تلقائياً",
                details = "تم تصنيف ${entities.size} تطبيقاً إلى مجلداتها باستخدام Gemini.",
                status = ActionStatus.SUCCESS,
                actionType = "AUTO_CATEGORIZE"
            )
        }
    }

    suspend fun moveAppToFolder(app: InstalledAppInfo, targetFolder: AppFolder) {
        val previousFolder = app.folder.name
        val existing = appOrganizationDao.getOrganization(app.packageName)
        appOrganizationDao.upsertOrganization(
            AppOrganizationEntity(
                packageName = app.packageName,
                folderKey = targetFolder.name,
                isHidden = existing?.isHidden ?: app.isHidden,
                lastSummary = existing?.lastSummary ?: app.lastSummary
            )
        )
        val undoPayload = JSONObject().apply {
            put("type", "UNDO_MOVE_APP")
            put("packageName", app.packageName)
            put("previousFolder", previousFolder)
        }.toString()

        actionLogRepository.logAction(
            title = "نقل «${app.label}» إلى مجلد ${targetFolder.titleAr}",
            details = "نُقل التطبيق من «${app.folder.titleAr}» إلى «${targetFolder.titleAr}».",
            status = ActionStatus.SUCCESS,
            actionType = "MOVE_APP",
            canUndo = true,
            undoPayload = undoPayload
        )
    }

    suspend fun toggleHideApp(app: InstalledAppInfo, hide: Boolean) {
        val existing = appOrganizationDao.getOrganization(app.packageName)
        appOrganizationDao.upsertOrganization(
            AppOrganizationEntity(
                packageName = app.packageName,
                folderKey = existing?.folderKey ?: app.folder.name,
                isHidden = hide,
                lastSummary = existing?.lastSummary ?: app.lastSummary
            )
        )
        val undoPayload = JSONObject().apply {
            put("type", "UNDO_HIDE_APP")
            put("packageName", app.packageName)
            put("wasHidden", !hide)
        }.toString()

        actionLogRepository.logAction(
            title = if (hide) "إخفاء «${app.label}»" else "إظهار «${app.label}»",
            details = if (hide) "تم إخفاء التطبيق غير المستخدم من القائمة الرئيسية." else "تمت إعادة إظهار التطبيق في القائمة.",
            status = ActionStatus.SUCCESS,
            actionType = "HIDE_APP",
            canUndo = true,
            undoPayload = undoPayload
        )
    }

    suspend fun restoreAppFolder(packageName: String, folderKey: String) {
        appOrganizationDao.updateFolder(packageName, folderKey)
    }

    suspend fun restoreAppHiddenState(packageName: String, isHidden: Boolean) {
        appOrganizationDao.updateHidden(packageName, isHidden)
    }

    suspend fun tryAndSummarizeApp(
        app: InstalledAppInfo,
        onProgress: ((String) -> Unit)? = null
    ): String {
        val gameGate = com.example.game.GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = app.packageName,
            label = app.label,
            knownFolder = app.folder
        )
        if (!gameGate.allowed) {
            actionLogRepository.logAction(
                title = "منع فتح لعبة «${app.label}» — إمكانية الوصول معطّلة",
                details = gameGate.explanationAr,
                status = ActionStatus.CANCELLED,
                actionType = "GAME_GATE_BLOCKED_ACCESSIBILITY"
            )
            return gameGate.explanationAr
        }

        val service = ScreenStateBridge.getService()
        if (service == null) {
            val notice = if (gameGate.isGame) {
                com.example.game.GameAccessGate.buildStepByStepAccessibilityGuideAr(app.label)
            } else {
                "خدمة إمكانية الوصول غير مفعلة. لا يمكن قراءة شاشة التطبيق دون تفعيلها."
            }
            actionLogRepository.logAction(
                title = "تعذر تلخيص «${app.label}»",
                details = notice,
                status = ActionStatus.PENDING_APPROVAL,
                actionType = "SUMMARIZE_BLOCKED_ACCESSIBILITY"
            )
            return notice
        }

        ScreenStateBridge.setScreenReadActive(true)
        try {
            onProgress?.invoke("جارٍ فتح التطبيق…")
            val launchIntent = createLaunchIntent(context, app.packageName)
                ?: throw IllegalStateException("لا يمكن فتح التطبيق «${app.label}».")

            context.startActivity(launchIntent)
            delay(1500L)

            onProgress?.invoke("جارٍ قراءة الشاشة…")
            val capturedScreens = mutableListOf<String>()
            val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
            service.captureCurrentScreen()?.let { snap ->
                if (!snap.hasSensitiveSecurityField) {
                    val text = if (isPrivacyOn) snap.toMinimalPrivacyPromptText() else snap.toCompactPromptText()
                    capturedScreens.add(com.example.security.SensitiveDataScrubber.scrub(text))
                }
            }
            if (!isPrivacyOn && service.scrollForward()) {
                delay(1000L)
                service.captureCurrentScreen()?.let { snap ->
                    if (!snap.hasSensitiveSecurityField) {
                        capturedScreens.add(com.example.security.SensitiveDataScrubber.scrub(snap.toCompactPromptText()))
                    }
                }
            }

            if (capturedScreens.isEmpty()) {
                val truthfulNotice = "تم فتح تطبيق «${app.label}» بنجاح، لكن خدمة إمكانية الوصول لم تلتقط نصوصاً على شاشته."
                return truthfulNotice
            }

            onProgress?.invoke("جارٍ سؤال النموذج…")
            val summary = if (isPrivacyOn) {
                com.example.verifier.LocalScreenSummarizer.summarizeFromCapturedTexts(
                    appName = app.label,
                    packageName = app.packageName,
                    capturedScreenTexts = capturedScreens
                )
            } else {
                try {
                    // v1.0.29 (133): WithMeta variant so this logical model
                    // call is counted (via onModelRouteUsed) like every
                    // ViewModel call. Privacy-on path stays local (no model
                    // call, nothing to count).
                    val meta = geminiRepository.summarizeAppScreensWithMeta(
                        appName = app.label,
                        packageName = app.packageName,
                        capturedScreenTexts = capturedScreens,
                        onStatusUpdate = { status ->
                            onProgress?.invoke("جارٍ كتابة الملخص… ($status)")
                        }
                    )
                    onModelRouteUsed?.invoke(meta)
                    meta.value
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    com.example.verifier.LocalScreenSummarizer.summarizeFromCapturedTexts(
                        appName = app.label,
                        packageName = app.packageName,
                        capturedScreenTexts = capturedScreens
                    )
                }
            }

            onProgress?.invoke("جارٍ كتابة الملخص…")
            val existing = appOrganizationDao.getOrganization(app.packageName)
            appOrganizationDao.upsertOrganization(
                AppOrganizationEntity(
                    packageName = app.packageName,
                    folderKey = existing?.folderKey ?: app.folder.name,
                    isHidden = existing?.isHidden ?: app.isHidden,
                    lastSummary = summary
                )
            )

            actionLogRepository.logAction(
                title = "تجربة وتلخيص «${app.label}»",
                details = summary.take(180),
                status = ActionStatus.SUCCESS,
                actionType = "SUMMARIZE_APP"
            )
            return summary
        } finally {
            ScreenStateBridge.setScreenReadActive(false)
        }
    }

    private fun queryRecentUsageMap(): Map<String, Long> {
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val end = System.currentTimeMillis()
            val start = end - 60L * 24L * 60L * 60L * 1000L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_MONTHLY, start, end)
                ?: return emptyMap()
            stats.associate { it.packageName to it.lastTimeUsed }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun guessFolderHeuristic(pkg: String, label: String): AppFolder {
        val text = "$pkg $label".lowercase()
        return when {
            listOf("whatsapp", "telegram", "messenger", "signal", "viber", "chat", "sms", "dialer", "phone", "contacts", "discord", "واتس", "تليجرام", "اتصال", "رسائل")
                .any { text.contains(it) } -> AppFolder.COMMUNICATION
            listOf("docs", "sheets", "drive", "gmail", "outlook", "office", "slack", "teams", "zoom", "meet", "calendar", "notes", "keep", "عمل", "بريد", "ملاحظات", "تقويم")
                .any { text.contains(it) } -> AppFolder.WORK
            com.example.game.GameAccessGate.matchesGameHeuristic(pkg, label) -> AppFolder.GAMES
            listOf("amazon", "noon", "aliexpress", "ebay", "shop", "store", "market", "shein", "talabat", "hungerstation", "تسوق", "متجر", "طلبات")
                .any { text.contains(it) } -> AppFolder.SHOPPING
            listOf("youtube", "spotify", "netflix", "music", "video", "camera", "gallery", "photos", "tiktok", "instagram", "twitch", "وسائط", "فيديو", "موسيقى", "كاميرا", "صور")
                .any { text.contains(it) } -> AppFolder.MEDIA
            else -> AppFolder.TOOLS
        }
    }
}
