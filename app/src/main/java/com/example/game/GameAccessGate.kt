package com.example.game

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import com.example.model.AppFolder
import com.example.permissions.PermissionHelper

data class GameGateDecision(
    val allowed: Boolean,
    val isGame: Boolean,
    val appLabel: String,
    val explanationAr: String
)

/**
 * بوابة الألعاب (المرحلة 8 - أ):
 * قبل فتح أي لعبة، تتحقق فعلياً من تفعيل خدمة إمكانية الوصول (Accessibility).
 * إذا كانت غير مفعّلة، تمنع تشغيل اللعبة نهائياً وتقدّم إرشاداً عربياً خطوة بخطوة لتفعيلها.
 */
object GameAccessGate {

    private val GAME_KEYWORDS = listOf(
        "game", "games", "pubg", "chess", "puzzle", "roblox", "minecraft", "clash",
        "unity", "arcade", "racing", "shooter", "strategy", "trivia", "sudoku",
        "candy", "subway", "freefire", "garena", "supercell", "brawl", "ludo",
        "domino", "efootball", "fifa", "pes", "konami", "fortnite", "callofduty",
        "codm", "mobilelegends", "valorant", "genshin", "asphalt",
        "ألعاب", "العاب", "لعبة", "لعبه", "شطرنج", "لودو", "سباق", "كلمات",
        "ببجي", "روبلوكس", "ماينكرافت", "فيفا", "ايفتبول", "بيس", "كلاش"
    )

    fun matchesGameHeuristic(packageName: String, label: String): Boolean {
        val text = "$packageName $label".lowercase()
        return GAME_KEYWORDS.any { text.contains(it) }
    }

    fun isGameApp(
        context: Context,
        packageName: String,
        label: String = "",
        knownFolder: AppFolder? = null
    ): Boolean {
        if (knownFolder == AppFolder.GAMES) return true
        if (matchesGameHeuristic(packageName, label)) return true

        if (packageName.isNotBlank()) {
            val isSystemFlagGame = runCatching {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                val legacyGameFlag = @Suppress("DEPRECATION") ((appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0)
                val categoryGame = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                legacyGameFlag || categoryGame
            }.getOrDefault(false)
            if (isSystemFlagGame) return true
        }

        return false
    }

    fun buildStepByStepAccessibilityGuideAr(appLabel: String? = null): String {
        val cleanLabel = appLabel?.trim().orEmpty()
        val header = if (cleanLabel.isNotBlank()) {
            "لا يمكن فتح اللعبة «$cleanLabel» لأن خدمة إمكانية الوصول (Accessibility) غير مفعّلة."
        } else {
            "لا يمكن تشغيل الألعاب الآن لأن خدمة إمكانية الوصول (Accessibility) غير مفعّلة."
        }
        return """
            $header

            لتفعيل خدمة إمكانية الوصول خطوة بخطوة:
            1. اضغط على «فتح إعدادات إمكانية الوصول» أدناه.
            2. اختر «التطبيقات المثبّتة» أو «الخدمات المنزّلة»، ثم اختر «وكيل الهاتف - المساعد الذكي».
            3. فعّل المفتاح وأكّد السماح، ثم ارجع لفتح اللعبة بأمان.
        """.trimIndent()
    }

    fun checkBeforeOpeningApp(
        context: Context,
        packageName: String,
        label: String = "",
        knownFolder: AppFolder? = null
    ): GameGateDecision {
        val displayLabel = label.ifBlank { packageName }
        val isGame = isGameApp(
            context = context,
            packageName = packageName,
            label = label,
            knownFolder = knownFolder
        )
        if (!isGame) {
            return GameGateDecision(
                allowed = true,
                isGame = false,
                appLabel = displayLabel,
                explanationAr = ""
            )
        }
        val accessibilityEnabled = PermissionHelper.isAccessibilityEnabled(context)
        return if (accessibilityEnabled) {
            GameGateDecision(
                allowed = true,
                isGame = true,
                appLabel = displayLabel,
                explanationAr = ""
            )
        } else {
            GameGateDecision(
                allowed = false,
                isGame = true,
                appLabel = displayLabel,
                explanationAr = buildStepByStepAccessibilityGuideAr(displayLabel)
            )
        }
    }

    fun checkBeforeGameplay(
        context: Context,
        appLabel: String? = null
    ): GameGateDecision {
        val displayLabel = appLabel?.trim().orEmpty()
        val accessibilityEnabled = PermissionHelper.isAccessibilityEnabled(context)
        return if (accessibilityEnabled) {
            GameGateDecision(
                allowed = true,
                isGame = true,
                appLabel = displayLabel,
                explanationAr = ""
            )
        } else {
            GameGateDecision(
                allowed = false,
                isGame = true,
                appLabel = displayLabel,
                explanationAr = buildStepByStepAccessibilityGuideAr(displayLabel)
            )
        }
    }
}
