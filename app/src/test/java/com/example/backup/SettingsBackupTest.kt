package com.example.backup

import com.example.teach.LearnedAction
import com.example.teach.LearnedProcedure
import com.example.teach.LearnedStep
import com.example.teach.ProcedureStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupTest {

    private fun sampleBackup(): SettingsBackup {
        val procedure = LearnedProcedure(
            name = "تقرير الأخطاء",
            steps = listOf(
                LearnedStep(
                    action = LearnedAction.CLICK,
                    text = "إرسال",
                    packageName = "com.example.app"
                )
            ),
            createdAtMs = 1_700_000_000_000L,
            androidVersion = 34,
            appVersion = "1.0.49",
            status = ProcedureStatus.ACTIVE
        )
        return SettingsBackup(
            exportedAtMs = 1_700_000_100_000L,
            appVersion = "1.0.49",
            themeId = "cyberpunk-dark",
            preferences = mapOf(
                "ali_theme" to mapOf(
                    "theme_id" to PrefValue.Str("cyberpunk-dark")
                ),
                "wakeel_night_preferences" to mapOf(
                    "enabled" to PrefValue.Bool(true),
                    "hour" to PrefValue.LongVal(23L),
                    "ratio" to PrefValue.DoubleVal(0.5),
                    "label" to PrefValue.Str("ليلي"),
                    "dismissed" to PrefValue.StrSet(setOf("ب", "أ"))
                )
            ),
            memories = listOf(
                BackupMemory("اسمي علي", "CONVERSATION", 1.0, 1_700_000_000_000L),
                BackupMemory("أحب القهوة صباحًا", "CONVERSATION", 0.8, 1_700_000_050_000L)
            ),
            procedures = listOf(
                BackupProcedure(
                    name = procedure.name,
                    stepsJson = procedure.toJson().toString(),
                    createdAtMs = procedure.createdAtMs,
                    status = "ACTIVE"
                )
            )
        )
    }

    private fun decodeOk(raw: String): SettingsBackup {
        val result = SettingsBackupCodec.decode(raw)
        assertTrue("expected Ok, got $result", result is BackupDecodeResult.Ok)
        return (result as BackupDecodeResult.Ok).backup
    }

    private fun decodeError(raw: String): String {
        val result = SettingsBackupCodec.decode(raw)
        assertTrue("expected Error, got $result", result is BackupDecodeResult.Error)
        return (result as BackupDecodeResult.Error).messageAr
    }

    @Test
    fun roundTripPreservesEverything() {
        val original = sampleBackup()
        val decoded = decodeOk(SettingsBackupCodec.encode(original))
        assertEquals(original.exportedAtMs, decoded.exportedAtMs)
        assertEquals(original.appVersion, decoded.appVersion)
        assertEquals(original.themeId, decoded.themeId)
        assertEquals(original.preferences, decoded.preferences)
        assertEquals(original.memories, decoded.memories)
        assertEquals(original.procedures, decoded.procedures)
    }

    @Test
    fun emptyBackupRoundTrips() {
        val empty = SettingsBackup(0L, "1.0.50", null, emptyMap(), emptyList(), emptyList())
        assertEquals(empty, decodeOk(SettingsBackupCodec.encode(empty)))
    }

    @Test
    fun corruptJsonRejectedWithArabicMessage() {
        val message = decodeError("{هذا ليس json")
        assertTrue(message.contains("JSON"))
    }

    @Test
    fun blankFileRejected() {
        assertTrue(decodeError("  ").contains("فارغ"))
    }

    @Test
    fun wrongFormatMarkerRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.put("format", "something-else")
        assertTrue(decodeError(obj.toString()).contains("ليس ملف نسخ احتياطي"))
    }

    @Test
    fun unsupportedVersionRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.put("version", 99)
        assertTrue(decodeError(obj.toString()).contains("غير مدعوم"))
    }

    @Test
    fun unknownTopLevelFieldRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.put("apiKey", "secret")
        assertTrue(decodeError(obj.toString()).contains("غير معروفة"))
    }

    @Test
    fun disallowedPrefsFileRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONObject("preferences").put(
            "app_check",
            JSONObject().put(
                "token",
                JSONObject().put("t", "string").put("v", "x")
            )
        )
        assertTrue(decodeError(obj.toString()).contains("غير مسموحة"))
    }

    @Test
    fun themePrefsExtraKeyRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONObject("preferences").getJSONObject("ali_theme").put(
            "last_command_theme",
            JSONObject().put("t", "string").put("v", "ios-light")
        )
        assertTrue(decodeError(obj.toString()).contains("غير مسموح"))
    }

    @Test
    fun wrongPrefValueTypeRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONObject("preferences")
            .getJSONObject("wakeel_night_preferences")
            .getJSONObject("enabled")
            .put("v", "yes")
        assertTrue(decodeError(obj.toString()).contains("منطقية"))
    }

    @Test
    fun unknownPrefValueKindRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONObject("preferences")
            .getJSONObject("wakeel_night_preferences")
            .getJSONObject("enabled")
            .put("t", "bytes")
        assertTrue(decodeError(obj.toString()).contains("غير معروف"))
    }

    @Test
    fun invalidThemeIdRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.put("themeId", "../etc/passwd")
        assertTrue(decodeError(obj.toString()).contains("الثيم"))
    }

    @Test
    fun blankFactRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONArray("memories").getJSONObject(0).put("fact", "   ")
        assertTrue(decodeError(obj.toString()).contains("حقيقة"))
    }

    @Test
    fun confidenceOutOfRangeRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONArray("memories").getJSONObject(0).put("confidence", 1.5)
        assertTrue(decodeError(obj.toString()).contains("ثقة"))
    }

    @Test
    fun duplicateProcedureNameRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        val procedures = obj.getJSONArray("procedures")
        procedures.put(JSONObject(procedures.getJSONObject(0).toString()))
        assertTrue(decodeError(obj.toString()).contains("مكرر"))
    }

    @Test
    fun corruptProcedureStepsRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONArray("procedures").getJSONObject(0)
            .put("stepsJson", "{\"name\":\"x\",\"steps\":[]}")
        assertTrue(decodeError(obj.toString()).contains("تالفة أو فارغة"))
    }

    @Test
    fun invalidProcedureStatusRejected() {
        val obj = JSONObject(SettingsBackupCodec.encode(sampleBackup()))
        obj.getJSONArray("procedures").getJSONObject(0).put("status", "RUNNING")
        assertTrue(decodeError(obj.toString()).contains("حالة الإجراء"))
    }
}
