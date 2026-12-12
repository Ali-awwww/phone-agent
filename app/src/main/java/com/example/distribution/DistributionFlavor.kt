package com.example.distribution

import com.example.BuildConfig

/**
 * نكهة التوزيع (1.0.99، خطة القمة ٢): نسخة GitHub الافتراضية
 * بكامل القدرات، ونسخة Play أضيق أذونات بلا
 * MANAGE_EXTERNAL_STORAGE وبلا QUERY_ALL_PACKAGES.
 *
 * هنا مصدر الحقيقة الوحيد لما يتغير في نسخة Play ونصوص الإفصاح
 * العربية، حتى لا تنكسر قدرة صامتًا: كل حدّ مصرّح في الواجهة
 * والدليل ووثائق store/.
 */
object DistributionFlavor {

    val isPlay: Boolean get() = BuildConfig.IS_PLAY_FLAVOR

    /** قدرات محدودة في نسخة Play، مصرّحة للمستخدم كما هي. */
    fun limitedCapabilitiesAr(isPlay: Boolean = this.isPlay): List<String> =
        if (!isPlay) emptyList() else listOf(
            "قائمة التطبيقات: التطبيقات القابلة للفتح فقط " +
                "(استعلام MAIN/LAUNCHER)، لا كل الحزم المثبتة.",
            "فحص الملفات: التخزين المحدود أو مجلد تختاره " +
                "بنفسك (SAF) للفحص والتقرير، بلا وصول لكل " +
                "الملفات وبلا حذف من مجلد SAF في هذه النسخة.",
            "التحديثات: عبر Google Play فقط، لا تنزيل APK " +
                "من داخل التطبيق."
        )

    fun playDisclosureAr(isPlay: Boolean = this.isPlay): String? =
        if (!isPlay) null else
            "هذه نسخة Google Play أضيق أذونات: بلا وصول " +
                "لكل الملفات وبلا قراءة كل الحزم. " +
                limitedCapabilitiesAr(true).joinToString(" ")

    /** صف إذن قائمة التطبيقات كما يظهر في نسخة Play. */
    fun queryPackagesTitleAr(isPlay: Boolean = this.isPlay): String =
        if (isPlay) "قائمة التطبيقات القابلة للفتح (نسخة Play)"
        else "قراءة قائمة التطبيقات (QUERY_ALL_PACKAGES)"

    fun queryPackagesExplanationAr(isPlay: Boolean = this.isPlay): String =
        if (isPlay)
            "نسخة Play لا تطلب إذن قراءة كل الحزم: تعرض " +
                "وتصنّف وتبحث في التطبيقات القابلة للفتح " +
                "فقط عبر استعلام MAIN/LAUNCHER المعلن في " +
                "البيان. تطبيقات بلا أيقونة فتح قد لا تظهر."
        else
            "معلنة في التطبيق لعرض جميع التطبيقات المثبتة " +
                "على هاتفك وتصنيفها في مجلدات (تواصل، عمل، " +
                "ألعاب...) والبحث فيها وفتحها بأمرك."

    /** صف إذن فحص الملفات كما يظهر في نسخة Play. */
    fun storageTitleAr(isPlay: Boolean = this.isPlay): String =
        if (isPlay) "فحص ملفات محدود (نسخة Play)"
        else "إدارة وفحص ملفات الهاتف (MANAGE_EXTERNAL_STORAGE)"

    fun storageExplanationAr(isPlay: Boolean = this.isPlay): String =
        if (isPlay)
            "نسخة Play لا تطلب الوصول إلى كل الملفات: " +
                "الفحص داخل المجلدات المتاحة بالتخزين " +
                "المحدود، أو مجلد تختاره بنفسك من منتقي " +
                "النظام (SAF) فيُفحص ويُعرض تقريره بلا " +
                "حذف منه في هذه النسخة. النسخ الاحتياطي " +
                "والتصدير والاستيراد عبر منتقي ملفات النظام " +
                "(SAF) كما في كل النسخ."
        else
            "يتيح لأداة الملفات عند طلبها من المحادثة فحص " +
                "المجلدات الفارغة والملفات المؤقتة والمكررة " +
                "والكبيرة (باستثناء نظام Android)، مع طلب " +
                "الموافقة قبل كل دفعة ونقل المحذوفات إلى " +
                "سلة 7 أيام."

    /** رسالة أمر فحص الملفات قبل حوار الاختيار. */
    fun fileScanIntroAr(isPlay: Boolean = this.isPlay): String =
        if (isPlay)
            "هذه نسخة Play بلا إذن «الوصول إلى كل " +
                "الملفات»: اختر مجلدًا بنفسك لفحصه وعرض " +
                "تقريره (بلا حذف منه في هذه النسخة)، أو " +
                "تابع الفحص داخل المجلدات المتاحة " +
                "بالتخزين المحدود."
        else
            "لفحص تخزين الهاتف بالكامل واكتشاف المجلدات " +
                "الفارغة والملفات الزائدة، أحتاج أولاً إذن " +
                "«الوصول إلى كل الملفات». وإذا فضّلت عدم " +
                "منحه، سأتابع الفحص داخل المجلدات المتاحة " +
                "بالتخزين المحدود."
}
