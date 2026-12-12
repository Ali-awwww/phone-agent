package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.1.12 حارس رصد حديث: محاكاة قرار نموذج على شاشة، ثم
 * تغيّرها قبل التنفيذ (إشعار/انتقال/تطبيق آخر/قدم رصد) فيُبطل
 * القرار، وإعادة رصد وقرار جديد على الشاشة الحية فيُسمح.
 */
class FreshObservationGuardTest {

    private val own = "com.aistudio.phoneagent.wakeel"
    private val stampTexts = listOf(
        "الصور", "حذف", "مشاركة", "تعديل", "المفضلة", "بحث"
    )

    private fun decide(
        action: String = "TAP_ELEMENT",
        stampPackage: String = "com.example.gallery",
        stamp: List<String> = stampTexts,
        observedAtMs: Long = 1_000_000L,
        nowMs: Long = 1_005_000L,
        currentAvailable: Boolean = true,
        currentPackage: String = "com.example.gallery",
        currentTexts: List<String> = stampTexts
    ) = FreshObservationGuard.decide(
        actionName = action,
        stampPackage = stampPackage,
        stampTexts = stamp,
        stampObservedAtMs = observedAtMs,
        nowMs = nowMs,
        currentAvailable = currentAvailable,
        currentPackage = currentPackage,
        currentTexts = currentTexts,
        ownPackage = own
    )

    @Test
    fun freshSameScreenExecutesNormally() {
        assertTrue(decide().allowed)
        // تغير طفيف (شارة/ساعة) لا يبطل المسار الطبيعي.
        assertTrue(
            decide(
                currentTexts = stampTexts + "١٢:٤٥"
            ).allowed
        )
        // فعل لا يلمس الشاشة خارج الحارس أصلًا.
        assertTrue(
            decide(
                action = "SET_REMINDER",
                currentAvailable = false,
                currentPackage = "",
                currentTexts = emptyList()
            ).allowed
        )
    }

    @Test
    fun screenChangedBetweenDecisionAndExecutionInvalidates() {
        // حوار جديد غيّر الشاشة جوهريًا بعد قرار النموذج.
        val verdict = decide(
            currentTexts = listOf(
                "حذف نهائي؟", "إلغاء", "تأكيد", "لن يمكن التراجع"
            )
        )
        assertFalse(verdict.allowed)
        assertTrue(verdict.reasonAr.contains("تغيّرت الشاشة"))
        // الشاشة فرغت (انتقال/إغلاق) بعد القرار.
        assertFalse(decide(currentTexts = emptyList()).allowed)
        // تعذّر الرصد الحالي نفسه إبطال، لا تنفيذ أعمى.
        assertFalse(
            decide(
                currentAvailable = false,
                currentPackage = "",
                currentTexts = emptyList()
            ).allowed
        )
    }

    @Test
    fun foregroundAppChangedInvalidatesEvenWithSameLabel() {
        // زر «حذف» نفسه لكن في تطبيق آخر صار بالمقدمة.
        val verdict = decide(currentPackage = "com.example.mail")
        assertFalse(verdict.allowed)
        assertTrue(verdict.reasonAr.contains("بالمقدمة"))
    }

    @Test
    fun staleObservationAgeInvalidatesAndCoordinateCapIsTighter() {
        // موافقة علي تأخرت فوق حد الثلاثين ثانية.
        assertFalse(decide(nowMs = 1_031_000L).allowed)
        // إحداثيات لقطة: حدها عشر ثوانٍ ولو الشاشة مطابقة.
        assertTrue(
            decide(action = "TAP_AT", nowMs = 1_009_000L).allowed
        )
        assertFalse(
            decide(action = "TAP_AT", nowMs = 1_011_000L).allowed
        )
        assertFalse(
            decide(action = "DRAG_AT", nowMs = 1_011_000L).allowed
        )
    }

    @Test
    fun blindActionOnOwnScreenInvalidatesEvenWithoutStamp() {
        // خطوة خطة بلا ختم: تمرير/إحداثيات على شاشة الوكيل
        // نفسه تنفيذ أعمى يُبطل، ونقر مسمى يعيد المنفّذ حلّه.
        assertFalse(
            decide(
                action = "SWIPE",
                stampPackage = "",
                stamp = emptyList(),
                observedAtMs = 0L,
                currentPackage = own,
                currentTexts = listOf("الأوامر")
            ).allowed
        )
        assertTrue(
            decide(
                action = "TAP_ELEMENT",
                stampPackage = "",
                stamp = emptyList(),
                observedAtMs = 0L,
                currentPackage = "com.example.gallery"
            ).allowed
        )
    }

    @Test
    fun invalidationThenRedecisionOnLiveScreenAllows() {
        // محاكاة الحلقة: قرار على شاشة، تغيرت فأُبطل، رصد
        // جديد وقرار جديد مختوم بالشاشة الحية فيُسمح — وبسقف
        // إبطالات معلن يمنع حلقة لا نهائية.
        val liveTexts = listOf("حذف نهائي؟", "إلغاء", "تأكيد")
        assertFalse(decide(currentTexts = liveTexts).allowed)
        val redecided = decide(
            stamp = liveTexts,
            observedAtMs = 1_006_000L,
            nowMs = 1_008_000L,
            currentTexts = liveTexts
        )
        assertTrue(redecided.allowed)
        assertEquals(
            3, FreshObservationGuard.MAX_INVALIDATIONS_PER_TASK
        )
        assertEquals(
            1.0,
            FreshObservationGuard.similarity(
                setOf("أ", "ب"), setOf("أ", "ب")
            ),
            0.0
        )
    }
}
