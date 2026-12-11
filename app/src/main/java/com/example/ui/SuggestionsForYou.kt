package com.example.ui

/**
 * 1.0.85 «اقتراحات لك» (مبدأ Claude Code Setup مكيفًا):
 * اقتراحات من وقائع استخدام محلية قائمة فقط — لا شبكة ولا
 * تثبيت ولا تفعيل تلقائي؛ كل اقتراح يفتح وجهته القائمة
 * وعلي يقرر. بلا وقائع ناقصة لا اقتراحات (لا إزعاج).
 */
data class Suggestion(
    val action: SettingsCenterAction,
    val titleAr: String,
    val reasonAr: String,
    val testTag: String
)

object SuggestionsPolicy {

    const val MAX_SUGGESTIONS = 3

    /**
     * الوقائع من مصادر رخيصة قائمة في مركز الإعدادات:
     * مزوّد احتياطي جاهز، موصّلات وأدواتها، قفل التطبيق،
     * وعدد العادات المتعلمة. الترتيب بالأثر: استمرارية
     * الحصة، ثم قراءة الويب الآمنة عبر MCP يختاره علي
     * (بديل كشط الكوكيز المرفوض)، ثم القفل.
     */
    fun suggest(
        hasReadyProvider: Boolean,
        connectorCount: Int,
        enabledConnectorTools: Int,
        appLockEnabled: Boolean,
        habitsCount: Int
    ): List<Suggestion> {
        val out = mutableListOf<Suggestion>()
        if (!hasReadyProvider) {
            out += Suggestion(
                action = SettingsCenterAction.PROVIDERS,
                titleAr = "أضف مزوّدًا مجانيًا احتياطيًا",
                reasonAr = "بمفتاحك المجاني يكمل الوكيل " +
                    "عند نفاد الحصة",
                testTag = "suggestion_provider"
            )
        }
        if (connectorCount == 0) {
            out += Suggestion(
                action = SettingsCenterAction.CONNECTORS,
                titleAr = "موصّل قراءة ويب تختاره",
                reasonAr = "خادم MCP بمفتاحك، كل نداء " +
                    "بموافقتك — بلا كشط كوكيز",
                testTag = "suggestion_connector"
            )
        } else if (enabledConnectorTools == 0) {
            out += Suggestion(
                action = SettingsCenterAction.CONNECTORS,
                titleAr = "فعّل أداة من موصّلاتك",
                reasonAr = "عندك موصّل بلا أدوات مفعّلة — " +
                    "فعّل ما تثق به فقط، وكل نداء بموافقتك",
                testTag = "suggestion_connector_tools"
            )
        }
        if (!appLockEnabled) {
            out += Suggestion(
                action = SettingsCenterAction.ABOUT_LOCK,
                titleAr = "فعّل قفل التطبيق",
                reasonAr = "القفل مطفأ — بصمة أو اعتماد جهاز " +
                    "يحمي واجهة الوكيل وذاكرته",
                testTag = "suggestion_app_lock"
            )
        }
        if (habitsCount >= 3) {
            out += Suggestion(
                action = SettingsCenterAction.LEARNED,
                titleAr = "راجع عاداتك المتعلمة",
                reasonAr = "تعلّم الوكيل $habitsCount عادات — " +
                    "راجعها واحذف ما لا يمثّلك",
                testTag = "suggestion_habits"
            )
        }
        return out.take(MAX_SUGGESTIONS)
    }
}
