package com.example.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameMemoryTest {
    @Test fun encodeDecodeRoundTrip() {
        val m = LearnedGameMemory(
            packageName = "com.example.candy", label = "حلوى\tالمطابقة",
            genre = GameGenre.MATCH3, sessions = 2, totalActions = 30,
            controls = mapOf("العب" to 3, "التالي" to 1),
            worked = mapOf("SWIPE: ثلاثية" to 2),
            interruptions = mapOf("إعلان" to 1),
            lastGoalAr = "اجمع نجوم", lastStopReasonAr = "نفدت الطاقة", updatedAtMs = 42L
        )
        assertEquals(m, LearnedGameMemory.decode(m.encode()))
    }

    @Test fun mergeAccumulates() {
        val base = LearnedGameMemory("p", sessions = 1, totalActions = 10,
            controls = mapOf("العب" to 1))
        val merged = base.mergedWithSession(
            GameGenre.PUZZLE, 5, mapOf("العب" to 2), emptyMap(),
            mapOf("إعلان" to 1), "هدف", "توقف", 99L
        )
        assertEquals(2, merged.sessions)
        assertEquals(15, merged.totalActions)
        assertEquals(3, merged.controls["العب"])
        assertEquals(GameGenre.PUZZLE, merged.genre)
    }

    @Test fun genreDetectionAndStrategySafety() {
        assertEquals(GameGenre.MATCH3,
            GameGenreStrategy.detect("Candy Match", "com.x.candy", emptyList(), "العب"))
        assertEquals(GameGenre.IDLE_CLICKER,
            GameGenreStrategy.detect("Idle Tycoon", "com.x.idle", emptyList(), ""))
        assertEquals(GameGenre.PUZZLE,
            GameGenreStrategy.detect("لعبة ألغاز", "com.x.p", listOf("لغز اليوم"), ""))
        assertEquals(GameGenre.UNKNOWN,
            GameGenreStrategy.detect("شيء", "com.x.y", emptyList(), ""))
        assertTrue(GameGenreStrategy.strategyAr(GameGenre.MATCH3).contains("لا تستخدم معزّزات"))
    }

    @Test fun handoverCommands() {
        assertEquals(PlayHandoverCommand.TAKE_OVER, PlayHandoverCommands.parse("أنا ألعب"))
        assertEquals(PlayHandoverCommand.RESUME, PlayHandoverCommands.parse("كمّل أنت"))
        assertEquals(PlayHandoverCommand.STOP, PlayHandoverCommands.parse("أوقف اللعب"))
        assertNull(PlayHandoverCommands.parse("افتح واتساب وارسل رسالة طويلة جدا لصديقي عن اللعب"))
    }

    @Test fun reportLabelsModelKnowledgeSeparately() {
        val report = PlaySession.preGameReportAr(
            "لعبة", "هدف", listOf("مستوى 5"), listOf("العب"),
            memorySummaryAr = "من ذاكرتي المتعلمة: جلسة سابقة.",
            modelKnowledgeAr = "لعبة مطابقة مشهورة."
        )
        assertTrue(report.contains("حقائق من الشاشة الآن"))
        assertTrue(report.contains("من معرفة النموذج العامة (غير مؤكدة على الشاشة"))
        assertTrue(report.indexOf("حقائق من الشاشة") < report.indexOf("معرفة النموذج"))
    }
}
