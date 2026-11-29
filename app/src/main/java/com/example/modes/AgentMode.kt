package com.example.modes

/**
 * أوضاع الوكيل المعتمدة في المرحلة 8 (أدوات قابلة للاستدعاء بالصوت والنص):
 * - الوضع العادي (NORMAL)
 * - وضع التعلّم (LEARNING / learning_mode)
 * - وضع التنظيف (CLEANING / cleaning_mode)
 * - وضع السفر (TRAVEL / travel_mode)
 */
enum class AgentMode(
    val toolName: String,
    val titleAr: String,
    val shortBadgeAr: String,
    val descriptionAr: String,
    val promptInstructionAr: String
) {
    NORMAL(
        toolName = "normal_mode",
        titleAr = "الوضع العادي",
        shortBadgeAr = "عادي",
        descriptionAr = "الوضع الافتراضي المتوازن لجميع الأوامر والمهام.",
        promptInstructionAr = ""
    ),
    LEARNING(
        toolName = "learning_mode",
        titleAr = "وضع التعلّم",
        shortBadgeAr = "تعلّم",
        descriptionAr = "يضبط الردود للشرح التعليمي المنظم، ويُبرز تطبيقات الدراسة والعمل، ويجهّز تذكير المذاكرة.",
        promptInstructionAr = "الوضع النشط حالياً هو «وضع التعلّم»: قدّم شروحات تعليمية منظّمة وواضحة خطوة بخطوة مع تلخيص النقاط الأساسية، وساعد المستخدم في المذاكرة والبحث والتعلّم."
    ),
    CLEANING(
        toolName = "cleaning_mode",
        titleAr = "وضع التنظيف",
        shortBadgeAr = "تنظيف",
        descriptionAr = "يفحص التخزين والمجلدات الفارغة والملفات الزائدة، ويرصد التطبيقات غير المستخدمة، ويعرض سلة المهملات (7 أيام).",
        promptInstructionAr = "الوضع النشط حالياً هو «وضع التنظيف»: ركّز على تحرير المساحة وفحص المجلدات الفارغة والملفات المؤقتة والمكررة والتطبيقات غير المستخدمة وسلة المهملات (7 أيام) مع طلب الموافقة قبل أي حذف."
    ),
    TRAVEL(
        toolName = "travel_mode",
        titleAr = "وضع السفر",
        shortBadgeAr = "سفر",
        descriptionAr = "يُبرز تطبيقات الخرائط والتنقل والتواصل، يراجع التذكيرات النشطة، ويُقصّر الردود الصوتية للتنقل والشبكات الضعيفة.",
        promptInstructionAr = "الوضع النشط حالياً هو «وضع السفر»: اجعل الردود عملية ومباشرة ومختصرة تناسب السفر والتنقل وضعف الشبكة، مع أولوية للخرائط والمواصلات والتواصل والتذكيرات."
    );

    companion object {
        val selectableModes: List<AgentMode> = listOf(LEARNING, CLEANING, TRAVEL)

        fun fromName(raw: String?): AgentMode {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
        }

        fun fromToolName(toolName: String?): AgentMode? {
            return entries.firstOrNull { it.toolName == toolName }
        }
    }
}
