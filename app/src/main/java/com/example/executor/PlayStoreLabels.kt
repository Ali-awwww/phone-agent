package com.example.executor

/**
 * تسميات وروابط Play Store (v1.0.23).
 *
 * كود خالص Kotlin (بلا أندرويد) — القوائم تُمرَّر إلى السائق الذي ينقرها
 * عبر خدمة إمكانية الوصول.
 *
 * نمط قوائم التسميات المرشحة مأخوذ من BugReportDriver (v1.0.16) حرفياً:
 * تُجرَّب كل تسمية عربية/إنجليزية حتى تنجح واحدة، مع تقرير خطوة الفشل
 * بدل الفشل الصامت. التسميات العربية الفعلية لـ Play Store على XOS 14.5
 * **غير مؤكدة على الجهاز بعد** (بحث §1.3 و§3.3) — أول تشغيل حي على هاتف
 * علي قد يكشف تسمية مختلفة فتُضاف إلى القوائم؛ هذا تصميم مقصود لا نقص
 * يُخفى.
 */
object PlayStoreLabels {

    /** مرشحو زر «تثبيت» على صفحة تفاصيل التطبيق (بالترتيب — الدقيق أولاً). */
    val INSTALL_LABELS: List<String> = listOf(
        "تثبيت",
        "Install",
        "ثبّت",
        "تنزيل",
        "Download"
    )

    /**
     * مرشحو زر «فتح» بعد اكتمال التثبيت — ظهوره دليل اكتمال من الشاشة.
     * FIX ROUND 1 (D9): أُزيلت «Play» من القائمة — كانت تطابق جزئياً
     * ترويسة «Google Play» في كل صفحة فيُبلَّغ «تم التثبيت» كذباً على
     * صفحة تحميل/غير متوافقة. زر «فتح» الحقيقي تسميته «فتح»/«Open»
     * (و«تشغيل» للألعاب) — لا «Play» وحدها أبداً.
     */
    val OPEN_LABELS: List<String> = listOf(
        "فتح",
        "Open",
        "تشغيل"
    )

    /** مرشحو زر «إلغاء التثبيت» — ظهوره على صفحة التفاصيل يعني «مثبّت أصلاً». */
    val UNINSTALL_LABELS: List<String> = listOf(
        "إلغاء التثبيت",
        "الغاء التثبيت",
        "Uninstall"
    )

    /** نصوص حالة التنزيل/التثبيت الجاري على صفحة التفاصيل. */
    val DOWNLOADING_TEXTS: List<String> = listOf(
        "جارٍ التنزيل",
        "جاري التنزيل",
        "جارٍ التثبيت",
        "جاري التثبيت",
        "قيد التنزيل",
        "قيد التثبيت",
        "Downloading",
        "Installing",
        "Pending",
        "قيد الانتظار"
    )

    /** نصوص شاشة الدفع/الشراء — ظهور أي منها يوقف المهمة (بحث §2 بند 5). */
    val PAYMENT_TEXTS: List<String> = listOf(
        "تأكيد الدفع",
        "إتمام الشراء",
        "شراء الآن",
        "ادفع الآن",
        "بطاقة ائتمان",
        "أضف بطاقة",
        // v1.0.26 (98): «السعر» removed — same false PAYWALL as in
        // GenericTaskEngine.detectStopConditionFromTexts: a free app's
        // page showing in-app-purchase prices matched it as a substring.
        "اشترك الآن",
        "payment",
        "checkout",
        "buy now",
        "confirm purchase"
    )

    /** نصوص تحذير Play Protect — ظهور أي منها يوقف المهمة فوراً (بحث §2 بند 8). */
    val PLAY_PROTECT_TEXTS: List<String> = listOf(
        "Play Protect",
        "تطبيق غير موثوق",
        "قد يكون ضاراً",
        "تطبيق ضار",
        "غير آمن",
        "تحذير أمان",
        "تم حظر التثبيت"
    )

    /** نص «مثبّت» / «تم التثبيت» على صفحة التفاصيل بعد الاكتمال. */
    val INSTALLED_TEXTS: List<String> = listOf(
        "تم التثبيت",
        "مثبّت",
        "Installed"
    )

    /**
     * رابط صفحة تفاصيل تطبيق (يُفتح بنية VIEW — المتجر يلتقط مخطط market://
     * مباشرة، وإلا يفتح المتصفح صفحة الويب للمتجر).
     * لا يُبنى الرابط إلا لحزمة صالحة (isValidPackageName) — السائق يتحقق.
     */
    fun detailsUri(packageName: String): String = "market://details?id=$packageName"

    /**
     * رابط بحث المتجر باسم التطبيق (الاسم يُرمَّز كاستعلام بحث).
     * FIX ROUND 1 (N4): ترميز بالمئة عبر URLEncoder — العربية تُرمَّز
     * (%XX) و«%» نفسها تُرمَّز (%25)؛ قبلها كانت العربية تُترك خاماً
     * و«%» بلا ترميز.
     */
    fun searchUri(query: String): String {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return "market://search?q=$encoded"
    }

    /** رابط ويب احتياطي لصفحة التفاصيل (إن لم يلتقط أي تطبيق مخطط market://). */
    fun webDetailsUri(packageName: String): String =
        "https://play.google.com/store/apps/details?id=$packageName"
}
