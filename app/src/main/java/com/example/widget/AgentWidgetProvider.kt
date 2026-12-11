package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.ali.theme.AliThemes
import com.example.MainActivity
import com.example.R
import com.example.executor.TaskSurvivalStore
import com.example.system.EntryDestination

/**
 * ودجت الشاشة الرئيسية: أمر سريع (يفتح المحادثة جاهزًا للكتابة)،
 * زر صوتي، وحالة مختصرة (جاهز/يعمل). الألوان من ثيم علي المثبّت
 * قدر ما تسمح RemoteViews (نصوص وأيقونات ملوّنة؛ الخلفية محايدة
 * مستديرة لأن تلوينها برمجيًا يفقد الاستدارة).
 *
 * قرار صريح: الزر الصوتي لا يبدأ الميكروفون من الودجت نفسه —
 * بدء التقاط صوت من الخلفية غير آمن ومقيّد في أندرويد الحديث —
 * بل يفتح التطبيق على وضع الاستماع مباشرة (نفس مسار إشعار
 * كلمة التنبيه)، فيبدأ الاستماع في الواجهة فورًا.
 */
class AgentWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        /** تحديث كل الودجتات (عند بدء/انتهاء تنفيذ مهمة). */
        fun refresh(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, AgentWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                val views = buildViews(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }

        private fun entryPendingIntent(
            context: Context,
            destination: EntryDestination,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(
                    EntryDestination.EXTRA_ENTRY_DESTINATION,
                    destination.extraValue
                )
            }
            return PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_agent)
            // ألوان الثيم المثبّت (نفس تفضيلات theme-core).
            val themeId = context
                .getSharedPreferences("ali_theme", Context.MODE_PRIVATE)
                .getString("theme_id", null)
            val theme = AliThemes.byId(themeId)
            views.setTextColor(R.id.widget_title, theme.colors.onBackground.toArgb())
            views.setTextColor(
                R.id.widget_status, theme.colors.onSurfaceVariant.toArgb()
            )
            views.setTextColor(
                R.id.widget_quick_label, theme.colors.onPrimary.toArgb()
            )
            views.setTextColor(
                R.id.widget_voice_label, theme.colors.onPrimary.toArgb()
            )
            views.setInt(
                R.id.widget_quick_icon, "setColorFilter",
                theme.colors.onPrimary.toArgb()
            )
            views.setInt(
                R.id.widget_voice_icon, "setColorFilter",
                theme.colors.onPrimary.toArgb()
            )
            // حالة صادقة من لقطة نجاة المهمة.
            val task = runCatching {
                TaskSurvivalStore(context).loadInterrupted()
            }.getOrNull()
            views.setTextViewText(
                R.id.widget_status,
                WidgetStatus.statusAr(task, System.currentTimeMillis())
            )
            views.setOnClickPendingIntent(
                R.id.widget_quick,
                entryPendingIntent(context, EntryDestination.COMMANDS, 4201)
            )
            views.setOnClickPendingIntent(
                R.id.widget_voice,
                entryPendingIntent(context, EntryDestination.VOICE, 4202)
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                entryPendingIntent(context, EntryDestination.COMMANDS, 4203)
            )
            return views
        }
    }
}
