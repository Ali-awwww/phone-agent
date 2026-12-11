package com.example.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.64 — نسخ احتياطي تلقائي محلي: استحقاق أسبوعي بحدوده،
 * تدوير لآخر ٣، الإيقاف يمنع الإنشاء ولا يحذف، وصيغة النسخة
 * التلقائية تجتاز نفس تحقق الاستيراد الصارم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoBackupTest {

    private lateinit var context: Context
    private lateinit var store: AutoBackupStore

    private val now = 1_800_000_000_000L
    private val week = AutoBackupLogic.WEEK_MS
    private val day = 86_400_000L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        cleanState()
        store = AutoBackupStore(context)
    }

    @After
    fun teardown() {
        cleanState()
    }

    private fun cleanState() {
        File(context.filesDir, AutoBackupStore.DIRECTORY_NAME)
            .deleteRecursively()
        context.getSharedPreferences(
            AutoBackupStore.PREFS, Context.MODE_PRIVATE
        ).edit().clear().commit()
    }

    private fun seedFile(createdAtMs: Long) {
        val dir = store.directory
        dir.mkdirs()
        val backup = SettingsBackup(
            exportedAtMs = createdAtMs,
            appVersion = "1.0.64",
            themeId = null,
            preferences = emptyMap(),
            memories = listOf(
                BackupMemory("حقيقة مزروعة", "CONVERSATION", 1.0, createdAtMs)
            ),
            procedures = emptyList()
        )
        File(dir, AutoBackupLogic.fileName(createdAtMs))
            .writeText(SettingsBackupCodec.encode(backup), Charsets.UTF_8)
    }

    // ---------- منطق نقي ----------

    @Test
    fun dueBoundaries() {
        // لا نسخة قط: مستحقة.
        assertTrue(AutoBackupLogic.isDue(true, null, now))
        assertTrue(AutoBackupLogic.isDue(true, 0L, now))
        // عند حد الأسبوع تمامًا: مستحقة، وقبله بميلي: لا.
        assertTrue(AutoBackupLogic.isDue(true, now - week, now))
        assertFalse(AutoBackupLogic.isDue(true, now - week + 1, now))
        assertFalse(AutoBackupLogic.isDue(true, now - day, now))
        // ساعة الجهاز رجعت (آخر إنشاء في المستقبل): لا تستحق.
        assertFalse(AutoBackupLogic.isDue(true, now + week, now))
        // مطفأ: لا تستحق أبدًا حتى بلا نسخ.
        assertFalse(AutoBackupLogic.isDue(false, null, now))
        assertFalse(AutoBackupLogic.isDue(false, now - 2 * week, now))
    }

    @Test
    fun rotationKeepsNewestThreeAndIgnoresForeignNames() {
        val names = listOf(
            AutoBackupLogic.fileName(now - 40 * day),
            AutoBackupLogic.fileName(now),
            AutoBackupLogic.fileName(now - 20 * day),
            AutoBackupLogic.fileName(now - 10 * day),
            AutoBackupLogic.fileName(now - 30 * day),
            "ملف-آخر.txt",
            "auto-backup-abc.json",
            "auto-backup-123.json.tmp"
        )
        assertEquals(
            setOf(
                AutoBackupLogic.fileName(now - 40 * day),
                AutoBackupLogic.fileName(now - 30 * day)
            ),
            AutoBackupLogic.namesToDelete(names).toSet()
        )
        // ٣ أو أقل: لا حذف.
        assertTrue(
            AutoBackupLogic.namesToDelete(
                listOf(
                    AutoBackupLogic.fileName(now),
                    AutoBackupLogic.fileName(now - week),
                    AutoBackupLogic.fileName(now - 2 * week)
                )
            ).isEmpty()
        )
        assertNull(AutoBackupLogic.parseCreatedAtMs("auto-backup-.json"))
        assertNull(AutoBackupLogic.parseCreatedAtMs("auto-backup-0.json"))
        assertEquals(
            now,
            AutoBackupLogic.parseCreatedAtMs(AutoBackupLogic.fileName(now))
        )
    }

    // ---------- المخزن الفعلي ----------

    @Test
    fun enabledByDefaultAndCreatesDecodableBackupWhenNone() = runBlocking {
        assertTrue(store.isEnabled())
        assertEquals(0, store.status().count)
        assertNull(store.status().latestAtMs)

        val result = store.runOnStartup("1.0.64", now)
        assertTrue(result is AutoBackupRunResult.Created)
        assertEquals(1, store.status().count)
        assertEquals(now, store.status().latestAtMs)
        assertNull(store.status().lastFailureAtMs)

        // نفس الصيغة حرفيًا: تجتاز تحقق الاستيراد الصارم نفسه،
        // وبلا أي ملف تفضيلات خارج قائمة السماح.
        val raw = store.readLatestRaw()
        assertTrue(raw != null)
        val decoded = SettingsBackupCodec.decode(raw!!)
        assertTrue(decoded is BackupDecodeResult.Ok)
        val backup = (decoded as BackupDecodeResult.Ok).backup
        assertTrue(
            backup.preferences.keys
                .all { it in SettingsBackupCodec.ALLOWED_PREF_FILES }
        )
        assertFalse(
            backup.preferences.containsKey(AutoBackupStore.PREFS)
        )

        // فتحة ثانية في نفس الأسبوع: لا نسخة جديدة.
        assertEquals(
            AutoBackupRunResult.NotDue,
            store.runOnStartup("1.0.64", now + day)
        )
        assertEquals(1, store.status().count)
    }

    @Test
    fun disabledPreventsCreationAndKeepsExisting() = runBlocking {
        seedFile(now - 2 * week)
        store.setEnabled(false)
        assertEquals(
            AutoBackupRunResult.NotDue,
            store.runOnStartup("1.0.64", now)
        )
        // الإيقاف لم يحذف النسخة القائمة.
        assertEquals(1, store.status().count)
        assertEquals(now - 2 * week, store.status().latestAtMs)
        assertFalse(store.status().enabled)
    }

    @Test
    fun weeklyCreationRotatesToLastThree() = runBlocking {
        seedFile(now - 30 * day)
        seedFile(now - 20 * day)
        seedFile(now - 10 * day)
        // أحدث نسخة قبل ١٠ أيام: مستحقة.
        val result = store.runOnStartup("1.0.64", now)
        assertTrue(result is AutoBackupRunResult.Created)
        assertEquals(3, store.status().count)
        assertEquals(now, store.status().latestAtMs)
        val kept = store.backupFiles().map { it.name }.toSet()
        assertFalse(
            kept.contains(AutoBackupLogic.fileName(now - 30 * day))
        )
        assertTrue(kept.contains(AutoBackupLogic.fileName(now)))
    }

    @Test
    fun deleteAllEmptiesAndDoesNotRecreateImmediately() = runBlocking {
        store.runOnStartup("1.0.64", now)
        assertEquals(1, store.deleteAll())
        assertEquals(0, store.status().count)
        assertNull(store.status().latestAtMs)
        assertNull(store.readLatestRaw())
        // الحذف اليدوي لا يُلغى في الفتحة التالية: النسخة
        // القادمة عند استحقاق الأسبوع من آخر إنشاء.
        assertEquals(
            AutoBackupRunResult.NotDue,
            store.runOnStartup("1.0.64", now + day)
        )
        assertTrue(
            store.runOnStartup("1.0.64", now + week)
                is AutoBackupRunResult.Created
        )
    }

    @Test
    fun failureIsRecordedForHonestStatus() = runBlocking {
        // مجلد النسخ محجوب بملف عادي: الإنشاء يفشل بلا انهيار.
        File(context.filesDir, AutoBackupStore.DIRECTORY_NAME)
            .writeText("حاجب", Charsets.UTF_8)
        assertEquals(
            AutoBackupRunResult.Failed,
            store.runOnStartup("1.0.64", now)
        )
        assertEquals(now, store.status().lastFailureAtMs)
        assertEquals(0, store.status().count)
    }
}
