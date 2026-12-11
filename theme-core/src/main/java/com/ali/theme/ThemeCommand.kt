package com.ali.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * نظام تحكّم الثيمات: تطبيق الثيمات (المتحكّم) يختار ثيمًا وتطبيقًا
 * ويضغط «تطبيق»، فيصل أمر لتطبيق علي المستهدف ويتغيّر ستايله.
 *
 * الأمان: المستقبِل محمي بصلاحية بمستوى التوقيع
 * ([PERMISSION_CONTROL])، فالنظام نفسه يرفض أي مرسِل غير موقّع
 * بنفس شهادة التطبيق المستقبِل — البثّ لا يحمل هوية مرسِله ليتحقق
 * منها المستقبِل يدويًا، لذلك صلاحية التوقيع هي الآلية الصحيحة
 * والوحيدة الموثوقة هنا. المتحكّم يتحقق أيضًا قبل الإرسال أن توقيع
 * الهدف يطابق توقيعه. تطبيقات الطرف الثالث لا تستطيع تغيير ستايل
 * تطبيقات علي، ولا يستطيع أي تطبيق تغيير تطبيق لا يضمّن هذه المكتبة
 * (حدّ عزل أندرويد).
 */
object AliThemeCommand {
    /** فعل أمر تطبيق الثيم. */
    const val ACTION_APPLY_THEME = "com.ali.theme.action.APPLY_THEME"

    /** صلاحية بمستوى التوقيع: لا يرسل الأمر إلا تطبيق بنفس الشهادة. */
    const val PERMISSION_CONTROL = "com.ali.theme.permission.CONTROL"

    /** علامة اكتشاف: التطبيق يعلنها في بيانه ليظهر في «تطبيقاتي». */
    const val META_ENABLED = "com.ali.theme.ENABLED"

    /** اسم عرض اختياري يعلنه التطبيق في بيانه. */
    const val META_APP_NAME = "com.ali.theme.APP_NAME"

    const val EXTRA_THEME_ID = "theme_id"

    internal const val PREFS_NAME = "ali_theme"
    internal const val KEY_THEME_ID = "theme_id"

    // تشخيص: آخر أمر وصل فعلًا لهذا التطبيق (ثيم + وقت)،
    // ليعرضه التطبيق التجريبي ونتأكد أن الأمر وصل لا أنه أُرسل فقط.
    internal const val KEY_LAST_COMMAND_THEME = "last_command_theme"
    internal const val KEY_LAST_COMMAND_AT = "last_command_at"

    /** حفظ اختيار الثيم بنفس مخزن منتقي الثيم داخل التطبيق. */
    fun persistThemeId(context: Context, themeId: String) {
        // commit لا apply: العملية قد تموت فور انتهاء المستقبِل،
        // ونريد الحفظ مضمونًا ليُطبَّق عند التشغيل التالي.
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_ID, themeId)
            .commit()
    }

    /** معرّف الثيم المحفوظ حاليًا إن وجد. */
    fun persistedThemeId(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_ID, null)

    /** آخر أمر ثيم وصل لهذا التطبيق: (معرّف الثيم، وقت الوصول) أو null. */
    fun lastReceivedCommand(context: Context): Pair<String, Long>? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val themeId = prefs.getString(KEY_LAST_COMMAND_THEME, null) ?: return null
        val at = prefs.getLong(KEY_LAST_COMMAND_AT, 0L)
        return themeId to at
    }

    /**
     * إرسال أمر تطبيق ثيم لتطبيق مستهدف واحد.
     * يتحقق أولًا أن توقيع الهدف يطابق توقيع المرسِل؛
     * يعيد false دون إرسال إن لم يطابق أو لم يوجد التطبيق.
     */
    fun sendApplyTheme(context: Context, targetPackage: String, themeId: String): Boolean {
        if (AliThemes.all.none { it.id == themeId }) return false
        if (!sameSignature(context, targetPackage)) return false
        val intent = Intent(ACTION_APPLY_THEME).apply {
            // مكوّن صريح: يضمن الوصول لمستقبِل البيان رغم قيود
            // البث الضمني في أندرويد 8+.
            setClassName(targetPackage, AliThemeCommandReceiver::class.java.name)
            putExtra(EXTRA_THEME_ID, themeId)
            // يصل حتى لو التطبيق متوقف مؤقتًا؛ الإيقاف القسري من
            // إعدادات النظام يبقى مانعًا حتى يشغّله المستخدم مرة.
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        }
        // تنبيه مهم (سبب عطل 0.4.0): لا تمرّر PERMISSION_CONTROL
        // وسيطًا ثانيًا هنا — ذلك الوسيط (receiverPermission) يعني
        // «لا تسلّم إلا لتطبيقات تحمل الصلاحية»، والتطبيق المستهدف
        // لم يكن يعلن uses-permission فاستُبعد بصمت ولم يصله الأمر.
        // الحماية الصحيحة موجودة أصلًا: المستقبِل في البيان محمي
        // بـ android:permission، فالنظام يرفض أي مرسِل لا يحمل
        // صلاحية التوقيع، والمتحكّم يعلنها في بيانه.
        context.sendBroadcast(intent)
        return true
    }

    /** هل التطبيق المستهدف موقّع بنفس شهادة هذا التطبيق؟ */
    fun sameSignature(context: Context, targetPackage: String): Boolean {
        val pm = context.packageManager
        return try {
            @Suppress("DEPRECATION")
            pm.checkSignatures(context.packageName, targetPackage) ==
                PackageManager.SIGNATURE_MATCH
        } catch (e: Exception) {
            false
        }
    }

    /** تطبيق من تطبيقات علي المكتشفة على الجهاز. */
    data class AliApp(
        val packageName: String,
        val displayName: String,
    )

    /**
     * اكتشاف تطبيقات علي المثبّتة: نستعلم عن مستقبِلات أمر الثيم
     * (مرئية بفضل إعلان <queries> في بيان المتحكّم، دون صلاحية
     * رؤية كل الحزم)، ثم نبقي فقط من أعلن علامة الاكتشاف
     * وطابق توقيعه توقيع المتحكّم، ونستثني المتحكّم نفسه.
     */
    fun discoverAliApps(context: Context): List<AliApp> {
        val pm = context.packageManager
        val intent = Intent(ACTION_APPLY_THEME)
        val receivers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryBroadcastReceivers(
                intent,
                PackageManager.ResolveInfoFlags.of(
                    PackageManager.GET_META_DATA.toLong()
                )
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryBroadcastReceivers(intent, PackageManager.GET_META_DATA)
        }
        return receivers
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                val appInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(
                            pkg,
                            PackageManager.ApplicationInfoFlags.of(
                                PackageManager.GET_META_DATA.toLong()
                            )
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
                    }
                } catch (e: Exception) {
                    return@mapNotNull null
                }
                val meta = appInfo.metaData ?: return@mapNotNull null
                if (!meta.getBoolean(META_ENABLED, false)) return@mapNotNull null
                if (!sameSignature(context, pkg)) return@mapNotNull null
                val name = meta.getString(META_APP_NAME)
                    ?: pm.getApplicationLabel(appInfo).toString()
                AliApp(pkg, name)
            }
            .sortedBy { it.displayName }
    }
}

/**
 * مستقبِل أمر الثيم — يُدمج تلقائيًا في أي تطبيق يضمّن المكتبة.
 * محمي بصلاحية التوقيع في البيان، فلا يصله إلا أمر من تطبيق
 * موقّع بنفس الشهادة. يحفظ الاختيار؛ وإن كان التطبيق يعمل
 * يلتقطه [AliThemeController] حيًا عبر مستمع التفضيلات،
 * وإلا يُطبَّق عند التشغيل التالي.
 */
class AliThemeCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AliThemeCommand.ACTION_APPLY_THEME) return
        val themeId = intent.getStringExtra(AliThemeCommand.EXTRA_THEME_ID) ?: return
        // معرّف غير معروف في الكتالوج يُتجاهل بصمت.
        if (AliThemes.all.none { it.id == themeId }) return
        AliThemeCommand.persistThemeId(context, themeId)
        // سجلّ تشخيصي لآخر أمر وصل، بنفس الحفظ المضمون.
        context.applicationContext
            .getSharedPreferences(AliThemeCommand.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(AliThemeCommand.KEY_LAST_COMMAND_THEME, themeId)
            .putLong(AliThemeCommand.KEY_LAST_COMMAND_AT, System.currentTimeMillis())
            .commit()
    }
}
