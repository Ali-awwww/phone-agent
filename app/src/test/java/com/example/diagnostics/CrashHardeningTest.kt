package com.example.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.1.0 (تصليب ضد التعطل): سجل أعطال محلي اختياري بلا
 * محتوى حساس — صنف الخطأ ومواضع الكود فقط، إطفاء يوقف
 * الحفظ، مسح يفرّغ، أخطاء محروسة مخنوقة، وسجلات قديمة
 * تُنقّى عند القراءة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashHardeningTest {

    private lateinit var store: DiagnosticsStore

    @Before
    fun setup() {
        val context: Context =
            ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(
            DiagnosticsStore.PREFS, Context.MODE_PRIVATE
        ).edit().clear().commit()
        store = DiagnosticsStore(context)
    }

    @Test
    fun `لا رسالة خطأ في السجل ولو حملت نصا حساسا`() {
        store.recordCrash(
            IllegalStateException("سر علي: افتح واتساب واكتب كذا")
        )
        val record = store.crashes().single()
        assertEquals("IllegalStateException", record.summary)
        assertFalse(record.stack.contains("سر علي"))
        assertFalse(record.stack.contains("واتساب"))
        assertTrue(record.stack.contains("CrashHardeningTest"))
    }

    @Test
    fun `الإطفاء يوقف الحفظ والمسح يفرغ`() {
        assertTrue(store.crashLogEnabled())
        store.recordCrash(RuntimeException("x"))
        assertEquals(1, store.crashes().size)
        store.clearCrashes()
        assertTrue(store.crashes().isEmpty())
        store.setCrashLogEnabled(false)
        assertFalse(store.crashLogEnabled())
        store.recordCrash(RuntimeException("x"))
        store.recordGuarded("accessibility-event", RuntimeException("x"))
        assertTrue(store.crashes().isEmpty())
        store.setCrashLogEnabled(true)
        store.recordCrash(RuntimeException("x"))
        assertEquals(1, store.crashes().size)
    }

    @Test
    fun `خطأ محروس يسجل بفئته مرة ثم يخنق التكرار`() {
        store.recordGuarded(
            "accessibility-event",
            NullPointerException("نص شاشة حساس")
        )
        store.recordGuarded(
            "accessibility-event",
            NullPointerException("نص شاشة حساس")
        )
        val records = store.crashes()
        assertEquals(1, records.size)
        assertEquals(
            "accessibility-event: NullPointerException",
            records.single().summary
        )
        assertFalse(records.single().stack.contains("حساس"))
    }

    @Test
    fun `سجل قديم برسالة ينقى عند القراءة`() {
        val legacy = CrashRecord(
            atMs = 123L,
            summary = "IllegalStateException: رسالة فيها نص علي",
            stack = "java.lang.IllegalStateException: رسالة فيها نص علي\n" +
                "\tat com.example.Foo.bar(Foo.kt:42)\n" +
                "\tat com.example.Baz.qux(Baz.kt:7)"
        )
        val decoded = CrashLogCodec.decode(
            CrashLogCodec.encode(listOf(legacy))
        ).single()
        assertEquals("IllegalStateException", decoded.summary)
        assertFalse(decoded.stack.contains("نص علي"))
        assertTrue(decoded.stack.contains("com.example.Foo.bar(Foo.kt:42)"))
    }
}
