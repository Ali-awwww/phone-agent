package com.example.tools

import com.example.data.ai.DecisionSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 1.1.18: بصمة الاستقرار الخفيفة — تكافؤ الحكم مع البصمة القديمة
 * المبنية على رصد كامل، باتجاه محافظ: استقرار الخفيفة يلزم
 * استقرار القديمة، واختلافها الزائد (خام لا منظّف، تكرار محسوب)
 * ينتظر للمهلة فقط ولا يعلن استقرارًا متسرعًا.
 */
class LightFingerprintTest {

    private data class Node(
        val text: String = "",
        val desc: String = "",
        val clickable: Boolean = false,
        val password: Boolean = false,
        val visible: Boolean = true,
        val enabled: Boolean = true,
        val bounds: Boolean = true
    )

    private fun light(pkg: String, nodes: List<Node>): String {
        val builder = LightScreenFingerprint(pkg)
        nodes.forEachIndexed { index, node ->
            builder.addNode(
                scannedIndex = index + 1,
                visible = node.visible,
                enabled = node.enabled,
                password = node.password,
                text = node.text,
                description = node.desc,
                clickable = node.clickable,
                boundsNonEmpty = node.bounds
            )
        }
        return builder.finish()
    }

    /** مدخلات البصمة القديمة كما يبنيها الاستخراج الكامل (بلا تنقية هنا). */
    private fun old(pkg: String, nodes: List<Node>): String {
        val visibleTexts = linkedSetOf<String>()
        val clickableLabels = linkedSetOf<String>()
        var elements = 0
        nodes.forEachIndexed { index, node ->
            if (index + 1 > 500 || !node.visible || !node.enabled || node.password) {
                return@forEachIndexed
            }
            val text = node.text.trim()
            val desc = node.desc.trim()
            val label = text.ifEmpty { desc }
            if (label.isNotEmpty()) visibleTexts.add(label)
            if (node.clickable && label.isNotEmpty()) clickableLabels.add(label)
            if ((label.isNotEmpty() || node.clickable) && elements < 80 && node.bounds) {
                elements++
            }
        }
        return screenFingerprint(pkg, visibleTexts.toList(), clickableLabels.toList(), elements)
    }

    private val base = listOf(
        Node(text = "الرئيسية"),
        Node(text = "حذف", clickable = true),
        Node(desc = "بحث", clickable = true),
        Node(text = "فقرة شرح طويلة على الشاشة")
    )

    @Test
    fun identicalScreensStableInBoth() {
        assertEquals(light("com.x", base), light("com.x", base))
        assertEquals(old("com.x", base), old("com.x", base))
    }

    @Test
    fun textChangeDetectedInBoth() {
        val changed = base.mapIndexed { i, n ->
            if (i == 3) n.copy(text = "فقرة مختلفة") else n
        }
        assertNotEquals(light("com.x", base), light("com.x", changed))
        assertNotEquals(old("com.x", base), old("com.x", changed))
    }

    @Test
    fun clickableLabelChangeDetectedInBoth() {
        val changed = base.mapIndexed { i, n ->
            if (i == 1) n.copy(text = "تأكيد") else n
        }
        assertNotEquals(light("com.x", base), light("com.x", changed))
        assertNotEquals(old("com.x", base), old("com.x", changed))
    }

    @Test
    fun textBecomingClickableDetectedInBoth() {
        val changed = base.mapIndexed { i, n ->
            if (i == 0) n.copy(clickable = true) else n
        }
        assertNotEquals(light("com.x", base), light("com.x", changed))
        assertNotEquals(old("com.x", base), old("com.x", changed))
    }

    @Test
    fun packageChangeDetectedInBoth() {
        assertNotEquals(light("com.x", base), light("com.y", base))
        assertNotEquals(old("com.x", base), old("com.y", base))
    }

    @Test
    fun elementAppearingDetectedInBoth() {
        val changed = base + Node(clickable = true)
        assertNotEquals(light("com.x", base), light("com.x", changed))
        assertNotEquals(old("com.x", base), old("com.x", changed))
    }

    @Test
    fun passwordAndInvisibleNodesExcludedInBoth() {
        val withHidden = base + listOf(
            Node(text = "سر", password = true),
            Node(text = "مخفي", visible = false),
            Node(text = "معطّل", enabled = false)
        )
        assertEquals(light("com.x", base), light("com.x", withHidden))
        assertEquals(old("com.x", base), old("com.x", withHidden))
    }

    @Test
    fun beyondCollectionCapIgnoredInBoth() {
        val many = (1..500).map { Node(text = "عنصر $it") }
        val changedBeyond = many + Node(text = "جديد بعد السقف")
        assertEquals(light("com.x", many), light("com.x", changedBeyond))
        assertEquals(old("com.x", many), old("com.x", changedBeyond))
    }

    @Test
    fun duplicateIsConservativeDifference() {
        // القديمة مجموعة تزيل التكرار فتراها مستقرة؛ الخفيفة
        // تحسبه فتنتظر للمهلة — اختلاف محافظ مصرّح، لا استقرار متسرع.
        // بلا حدود حتى لا يزيد عدد العناصر في البصمتين معًا.
        val duplicated = base + Node(text = "الرئيسية", bounds = false)
        assertEquals(old("com.x", base), old("com.x", duplicated))
        assertNotEquals(light("com.x", base), light("com.x", duplicated))
    }

    @Test
    fun simulatedFullCapturesDrop() {
        // شاشة مستقرة أصلًا: فحص ابتدائي + فحص بعد أول انتظار سريع.
        assertEquals(2, stabilityPollCount(timeoutMs = 3_000L, stableAtPoll = 1))
        assertEquals(5, simulatedFullCapturesPerGuardedStep(2, lightFingerprint = false))
        assertEquals(3, simulatedFullCapturesPerGuardedStep(2, lightFingerprint = true))
        // شاشة لا تستقر حتى المهلة: كل الفحوص كانت التقاطًا كاملًا.
        val neverStablePolls = stabilityPollCount(timeoutMs = 3_000L, stableAtPoll = Int.MAX_VALUE)
        assertEquals(22, neverStablePolls)
        assertEquals(25, simulatedFullCapturesPerGuardedStep(neverStablePolls, lightFingerprint = false))
        assertEquals(3, simulatedFullCapturesPerGuardedStep(neverStablePolls, lightFingerprint = true))
    }

    /** عدد نداءات البصمة في awaitScreenStable: ابتدائي + فحص بعد كل انتظار. */
    private fun stabilityPollCount(timeoutMs: Long, stableAtPoll: Int): Int {
        var polls = 1
        var elapsed = 0L
        var attempt = 0
        while (elapsed < timeoutMs) {
            val waitMs = DecisionSpeed.stabilityPollMs(attempt)
            elapsed += waitMs
            attempt++
            polls++
            if (attempt >= stableAtPoll) return polls
        }
        return polls
    }
}
