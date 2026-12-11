package com.example.service

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.executor.TaskSurvivalStore
import com.example.system.EntryDestination
import com.example.widget.WidgetStatus

/**
 * بلاطة إعدادات سريعة: أمر صوتي للوكيل من لوحة النظام.
 *
 * نفس قرار الودجت الموثق: لا ميكروفون من الخلفية — الضغطة تفتح
 * التطبيق على وضع الاستماع مباشرة (EntryDestination.VOICE) فيبدأ
 * الالتقاط في الواجهة. الحالة صادقة من نفس مصدر الودجت
 * (WidgetStatus + لقطة نجاة المهمة): «يعمل الآن» فقط للقطة
 * حديثة، وإلا «جاهز لأمرك». تُحدَّث عند ظهور اللوحة
 * (onStartListening) — بلاطة غير نشطة، فلا ادعاء تحديث حي
 * واللوحة مغلقة.
 */
class VoiceTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTile()
    }

    // الفرع المهجور محروس بـ SDK < 34 فقط؛ API 34+ يستعمل
    // PendingIntent أعلاه — كتم lint لهذا السبب الموثق.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(
                EntryDestination.EXTRA_ENTRY_DESTINATION,
                EntryDestination.VOICE.extraValue
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // API 34+: startActivityAndCollapse(Intent) مهجورة؛
            // النسخة بـ PendingIntent هي المطلوبة.
            val pending = PendingIntent.getActivity(
                this, 4301, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val task = runCatching {
            TaskSurvivalStore(this).loadInterrupted()
        }.getOrNull()
        val now = System.currentTimeMillis()
        tile.label = getString(R.string.tile_voice_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_shortcut_voice)
        tile.state = if (WidgetStatus.isRunning(task, now)) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = WidgetStatus.statusAr(task, now)
        }
        tile.contentDescription =
            getString(R.string.tile_voice_label) + " — " +
            WidgetStatus.statusAr(task, now)
        tile.updateTile()
    }
}
