package com.example.privacy

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ActionLogEntity
import com.example.data.local.PhoneAgentDatabase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حذف كل بياناتي (1.0.94): زرع بيانات حقيقية في قاعدة
 * البيانات والتفضيلات والملفات ثم حذف شامل والتحقق أن
 * لا شيء بقي إلا سجل حدث واحد بلا محتوى محذوف.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeleteAllDataTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `جرد مصرّح بما يحذف وما لا يملكه التطبيق`() {
        assertTrue(
            DeleteAllDataPolicy.deletedInventoryAr.size >= 8
        )
        assertTrue(
            DeleteAllDataPolicy.notOwnedInventoryAr
                .any { it.contains("صدّرتها خارج") }
        )
        assertTrue(
            DeleteAllDataPolicy.notOwnedInventoryAr
                .any { it.contains("أذونات النظام") }
        )
        // مفاتيح وموصّلات وسماح دائم ضمن ملفات المسح.
        val known = DeleteAllDataPolicy.knownPrefsNames
        assertTrue("wakeel_free_providers" in known)
        assertTrue("wakeel_mcp_connectors" in known)
        assertTrue("graduated_approvals" in known)
    }

    @Test
    fun `حذف شامل يمسح قاعدة وتفضيلات وملفات ويبقي حدثا واحدا`() {
        val db = PhoneAgentDatabase.getInstance(context)
        // زرع: سجل قاعدة + تفضيلات أسرار/سماح + ملفات محلية.
        runBlocking(Dispatchers.IO) {
            // 1.1.17: رأس مهمة بسبب فشل — يجب أن يختفي
            // مع الحذف الشامل (جدول task_runs كله).
            db.taskRunDao().insertRun(
                com.example.data.local.TaskRunEntity(
                    taskId = "wipe-me",
                    commandAr = "أمر سري",
                    startedAtMs = 1_797_000_000_000L,
                    failureReason = "QUOTA_EXHAUSTED",
                    failureStage = "DECISION"
                )
            )
            db.actionLogDao().insertLog(
                ActionLogEntity(
                    title = "مهمة سرية للاختبار",
                    details = "محتوى يجب أن يختفي",
                    actionType = "GENERAL"
                )
            )
        }
        context.getSharedPreferences(
            "wakeel_free_providers", Context.MODE_PRIVATE
        ).edit().putString("key_groq", "مشفر-وهمي").commit()
        context.getSharedPreferences(
            "graduated_approvals", Context.MODE_PRIVATE
        ).edit().putString("grants", "TAP_IN_APP:واتساب").commit()
        context.getSharedPreferences(
            "ملف_جديد_مستقبلي", Context.MODE_PRIVATE
        ).edit().putString("x", "y").commit()
        val backupDir = File(context.filesDir, "auto-backups")
            .apply { mkdirs() }
        val backupFile = File(backupDir, "auto-backup-1.json")
            .apply { writeText("{}") }
        val sampleFile = File(context.cacheDir, "voice_cmd_1.m4a")
            .apply { writeText("صوت") }

        val result = runBlocking(Dispatchers.IO) {
            DeleteAllDataStore(context, db)
                .wipeAll(nowMs = 1_797_000_000_000L)
        }

        assertTrue("قاعدة البيانات حُذفت", result.databaseCleared)
        assertTrue(
            "ملفات تفضيلات ذات محتوى حُسبت",
            result.prefsFilesCleared >= 3
        )
        assertTrue("ملفات محلية حُذفت", result.filesDeleted >= 2)
        assertFalse(backupFile.exists())
        assertFalse(sampleFile.exists())
        assertTrue(
            context.getSharedPreferences(
                "wakeel_free_providers", Context.MODE_PRIVATE
            ).all.isEmpty()
        )
        assertTrue(
            context.getSharedPreferences(
                "graduated_approvals", Context.MODE_PRIVATE
            ).all.isEmpty()
        )
        assertTrue(
            "ملف مستقبلي غير معروف حُذف بالتعداد",
            context.getSharedPreferences(
                "ملف_جديد_مستقبلي", Context.MODE_PRIVATE
            ).all.isEmpty()
        )
        // الباقي الوحيد: سجل حدث الحذف بلا محتوى محذوف.
        val logs = runBlocking(Dispatchers.IO) {
            db.actionLogDao().observeAllLogs().first()
        }
        assertEquals(1, logs.size)
        assertEquals(
            DeleteAllDataPolicy.EVENT_ACTION_TYPE,
            logs.single().actionType
        )
        assertFalse(logs.single().details.contains("سرية"))
        assertEquals(1_797_000_000_000L, result.eventRecordedAtMs)
        // أسباب فشل المهام ذهبت مع رؤوسها.
        val runsAfter = runBlocking(Dispatchers.IO) {
            db.taskRunDao().observeAllRuns().first()
        }
        assertTrue(runsAfter.isEmpty())
        assertTrue(
            DeleteAllDataPolicy.deletedInventoryAr
                .any { it.contains("أسباب فشل المهام") }
        )
        // Keystore غير موجود تحت Robolectric: إما حُذف
        // المفتاح أو فشله مصرّح بفئة — لا فشل صامت.
        assertTrue(
            result.keystoreKeyDeleted ||
                result.failuresAr.any { it.contains("تشفير") } ||
                result.fullySucceeded
        )
        assertTrue(result.summaryAr().contains("سجل حدث واحد") ||
            result.summaryAr().contains("لم يكتمل"))
    }
}
