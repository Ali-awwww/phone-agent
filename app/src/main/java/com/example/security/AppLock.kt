// قفل اختياري للتطبيق (1.0.62): بصمة أو رمز/نمط الجهاز عند
// فتح التطبيق وعند العودة إليه بعد غياب أطول من مهلة قصيرة.
// افتراضيًا مطفأ تمامًا حتى لا يُفاجأ علي، وتفعيله/إطفاؤه
// نفسه يتطلب تحققًا ناجحًا مرة واحدة. القفل يحمي واجهة
// التطبيق فقط: لا يوقف مهمة جارية ولا إشعار التنفيذ ولا زر
// إيقافه، ولا يمنع أمرًا صوتيًا/مجدولًا قائمًا؛ الودجت
// والبلاطة والاختصارات تفتح التطبيق لكنها تصل لشاشة القفل.
// المصادقة بإطار أندرويد نفسه (BiometricPrompt) مع السماح
// باعتماد الجهاز دائمًا حتى لا يُقفل علي خارج تطبيقه أبدًا
// إن تعذّرت البصمة — واعتماد الجهاز داخل الحوار نفسه
// متاح من API 29، لذا القفل من أندرويد 10 فأحدث؛ على
// الأقدم غير متاح ويبقى الإعداد مطفأً مع رسالة عربية
// صادقة.
package com.example.security

import androidx.core.content.edit

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi

enum class AppLockAvailability {
    AVAILABLE,
    API_TOO_OLD,
    NO_DEVICE_CREDENTIAL
}

/**
 * منطق نقي لقرار القفل — قابل للاختبار بلا جهاز. أكواد خطأ
 * BiometricPrompt قيم ثابتة في الإطار؛ تُنسخ هنا أرقامًا حتى
 * لا يعتمد المنطق النقي على تحميل أصناف الإطار في اختبارات
 * JVM.
 */
object AppLockPolicy {
    /** مهلة العودة السريعة: غياب أقصر منها لا يعيد القفل. */
    const val GRACE_MS = 60_000L

    /**
     * أول إصدار يسمح باعتماد الجهاز داخل حوار
     * BiometricPrompt نفسه (setDeviceCredentialAllowed) —
     * بدونه قد يُقفل علي خارجًا إن تعذّرت البصمة.
     */
    const val MIN_SDK = 29

    // أكواد خطأ BiometricPrompt (قيم الإطار الثابتة).
    const val ERROR_HW_UNAVAILABLE = 1
    const val ERROR_UNABLE_TO_PROCESS = 2
    const val ERROR_TIMEOUT = 3
    const val ERROR_CANCELED = 5
    const val ERROR_LOCKOUT = 7
    const val ERROR_VENDOR = 8
    const val ERROR_LOCKOUT_PERMANENT = 9
    const val ERROR_USER_CANCELED = 10
    const val ERROR_NO_BIOMETRICS = 11
    const val ERROR_HW_NOT_PRESENT = 12
    const val ERROR_NEGATIVE_BUTTON = 13
    const val ERROR_NO_DEVICE_CREDENTIAL = 14
    const val ERROR_SECURITY_UPDATE_REQUIRED = 15

    fun availability(
        sdkInt: Int,
        deviceSecure: Boolean
    ): AppLockAvailability = when {
        sdkInt < MIN_SDK -> AppLockAvailability.API_TOO_OLD
        !deviceSecure -> AppLockAvailability.NO_DEVICE_CREDENTIAL
        else -> AppLockAvailability.AVAILABLE
    }

    /**
     * هل يجب عرض شاشة القفل الآن؟
     * - الإعداد مطفأ أو إصدار قديم: أبدًا.
     * - لم يُفتح القفل في هذه العملية بعد (فتح أول/إعادة
     *   تشغيل عملية): نعم.
     * - عودة بعد غياب بلغ المهلة أو تجاوزها: نعم؛ عودة
     *   أسرع من المهلة: لا.
     */
    fun requiresUnlock(
        enabled: Boolean,
        sdkInt: Int,
        unlockedInThisProcess: Boolean,
        backgroundedAtMs: Long?,
        nowMs: Long
    ): Boolean {
        if (!enabled || sdkInt < MIN_SDK) return false
        if (!unlockedInThisProcess) return true
        val backgroundedAt = backgroundedAtMs ?: return false
        return nowMs - backgroundedAt >= GRACE_MS
    }

    /** إلغاء من المستخدم نفسه (زر/رجوع/إلغاء النظام للطلب). */
    fun isUserCancel(errorCode: Int): Boolean =
        errorCode == ERROR_CANCELED ||
            errorCode == ERROR_USER_CANCELED ||
            errorCode == ERROR_NEGATIVE_BUTTON

    /** رسالة عربية صادقة لكل خطأ مصادقة، مع خطوة تالية واضحة. */
    fun errorMessageAr(errorCode: Int): String = when (errorCode) {
        ERROR_CANCELED, ERROR_USER_CANCELED, ERROR_NEGATIVE_BUTTON ->
            "أُلغي الفتح — اضغط «فتح» للمحاولة مجددًا."
        ERROR_LOCKOUT ->
            "محاولات كثيرة غير ناجحة — انتظر قليلًا ثم اضغط " +
                "«فتح» واستعمل رمز جهازك."
        ERROR_LOCKOUT_PERMANENT ->
            "البصمة مقفلة مؤقتًا من النظام — اضغط «فتح» " +
                "واستعمل رمز أو نمط جهازك."
        ERROR_NO_DEVICE_CREDENTIAL ->
            "لا قفل شاشة على هذا الجهاز — فعّل رمزًا أو نمطًا " +
                "في إعدادات الجهاز أولًا."
        ERROR_NO_BIOMETRICS, ERROR_HW_NOT_PRESENT ->
            "لا بصمة مسجلة على هذا الجهاز — اضغط «فتح» " +
                "واستعمل رمز أو نمط جهازك."
        ERROR_HW_UNAVAILABLE ->
            "حساس البصمة غير متاح الآن — اضغط «فتح» " +
                "واستعمل رمز جهازك."
        ERROR_TIMEOUT ->
            "انتهت مهلة المحاولة — اضغط «فتح» للمحاولة مجددًا."
        ERROR_SECURITY_UPDATE_REQUIRED ->
            "النظام يطلب تحديثًا أمنيًا للبصمة — اضغط «فتح» " +
                "واستعمل رمز جهازك."
        else ->
            "تعذّر التحقق — اضغط «فتح» للمحاولة مجددًا أو " +
                "استعمل رمز جهازك."
    }
}

/**
 * حالة جلسة القفل داخل العملية الواحدة: تنجو من إعادة إنشاء
 * النشاط (تدوير الشاشة) وتموت مع العملية، فإعادة تشغيل
 * التطبيق من الصفر تطلب الفتح من جديد.
 */
object AppLockSession {
    var unlockedAtMs: Long? = null
        private set
    var backgroundedAtMs: Long? = null
        private set

    fun markUnlocked(nowMs: Long) {
        unlockedAtMs = nowMs
        backgroundedAtMs = null
    }

    fun markBackgrounded(nowMs: Long) {
        backgroundedAtMs = nowMs
    }

    /** للاختبارات فقط. */
    fun resetForTest() {
        unlockedAtMs = null
        backgroundedAtMs = null
    }
}

/**
 * إعداد القفل في ملف تفضيلات خاص به، خارج قائمة النسخ
 * الاحتياطي عمدًا: استيراد نسخة لا يفعّل قفلًا ولا يطفيه.
 */
class AppLockStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        // commit مقصود كحفظ المفضلة: قرار أمان لا يضيع إن
        // قُتلت العملية فورًا بعد التبديل.
        prefs.edit(commit = true) {
            putBoolean(KEY_ENABLED, enabled)
        }
    }

    companion object {
        const val PREFS = "wakeel_app_lock"
        private const val KEY_ENABLED = "app_lock_enabled"
    }
}

object AppLockAuthenticator {

    fun availability(context: Context): AppLockAvailability {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val deviceSecure = keyguard?.isDeviceSecure == true
        return AppLockPolicy.availability(Build.VERSION.SDK_INT, deviceSecure)
    }

    /**
     * طلب تحقق واحد: بصمة أو اعتماد جهاز. النجاح/الخطأ
     * يُسلَّمان على الخيط الرئيسي. على إصدار أقدم من 29
     * يُبلَّغ خطأ صريح بدل أي ادعاء تحقق.
     */
    fun authenticate(
        activity: Activity,
        titleAr: String,
        subtitleAr: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, messageAr: String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < AppLockPolicy.MIN_SDK) {
            onError(
                AppLockPolicy.ERROR_HW_NOT_PRESENT,
                "قفل التطبيق غير متاح على إصدار أندرويد هذا " +
                    "(يحتاج أندرويد 10 أو أحدث)."
            )
            return
        }
        authenticateFramework(activity, titleAr, subtitleAr, onSuccess, onError)
    }

    @RequiresApi(29)
    private fun authenticateFramework(
        activity: Activity,
        titleAr: String,
        subtitleAr: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, messageAr: String) -> Unit
    ) {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(titleAr)
            .setSubtitle(subtitleAr)
            .apply {
                if (Build.VERSION.SDK_INT >= 30) {
                    // بصمة ضعيفة أو اعتماد جهاز: الرمز/النمط
                    // دائمًا بديل متاح حتى لا يُقفل علي خارجًا.
                    setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    setDeviceCredentialAllowed(true)
                }
            }
            .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?
                ) {
                    onSuccess()
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence?
                ) {
                    onError(
                        errorCode,
                        AppLockPolicy.errorMessageAr(errorCode)
                    )
                }
                // onAuthenticationFailed (بصمة غير مطابقة):
                // الحوار نفسه يبقى مفتوحًا ويعرض سببه ويتيح
                // إعادة المحاولة أو الرمز — لا نغلقه ولا
                // نكرر الطلب من عندنا.
            }
        )
    }
}
