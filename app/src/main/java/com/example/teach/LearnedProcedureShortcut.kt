package com.example.teach

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import com.example.MainActivity
import com.example.R

/**
 * اختصار شاشة رئيسية لإجراء متعلَّم من «أزراري» (v1.0.30).
 *
 * الضغط على الاختصار يفتح التطبيق على تبويب الاختبار ويشغّل
 * الإجراء فوراً (المعرّف يمرّ عبر AppContainer.pendingRunProcedureId
 * بنمط pendingWakeRequest نفسه). الاختصار مثبَّت بطلب المستخدم
 * الصريح (`requestPinShortcut` — النظام يعرض تأكيد التثبيت)، ولا
 * شيء يُثبَّت تلقائياً. معرّف الاختصار ثابت لكل إجراء
 * (`learned_procedure_<id>`) فإعادة التثبيت تحدّث الاختصار نفسه.
 */
object LearnedProcedureShortcut {
    const val EXTRA_RUN_PROCEDURE_ID = "com.example.phoneagent.EXTRA_RUN_PROCEDURE_ID"

    fun shortcutIntent(context: Context, procedureId: Long): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_RUN_PROCEDURE_ID, procedureId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

    /**
     * يطلب تثبيت اختصار للإجراء. يعيد false عندما لا يدعم المشغّل
     * التثبيت (أو رفض المستخدم التأكيد — النظام لا يكشف الرفض،
     * فالرسالة تقول «اطلب التثبيت» لا «تم التثبيت»).
     */
    fun pinProcedureShortcut(context: Context, procedureId: Long, procedureName: String): Boolean {
        // ShortcutManager من API 25 وتثبيت الاختصار من API 26؛
        // minSdk 24 فبدون الحارس ينهار على الأجهزة القديمة.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val cleanName = procedureName.trim().ifBlank { return false }
        val info = ShortcutInfo.Builder(context, "learned_procedure_$procedureId")
            .setShortLabel(cleanName)
            .setLongLabel(cleanName)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(shortcutIntent(context, procedureId))
            .build()
        return runCatching { manager.requestPinShortcut(info, null) }.getOrDefault(false)
    }
}
