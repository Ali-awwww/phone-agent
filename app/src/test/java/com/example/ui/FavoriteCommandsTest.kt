package com.example.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.text.filterByArabicQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.61 — أوامر مفضلة سريعة + بحث في المحادثة: حفظ/حذف/تكرار/حد
 * أقصى/تنقية أسرار، وتصفية بحث عربية متسامحة بعدّاد صادق. النقر
 * على رقاقة مسودة فقط بتصميم الواجهة (لا مسار تنفيذ في المنطق).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoriteCommandsTest {

    @Test
    fun addThenRemoveRoundTrip() {
        val added = FavoriteCommands.add(emptyList(), "افتح واتساب")
        assertTrue(added is FavoriteCommands.AddResult.Added)
        val favorites = (added as FavoriteCommands.AddResult.Added).favorites
        assertEquals(listOf("افتح واتساب"), favorites)
        assertTrue(FavoriteCommands.isFavorite(favorites, "افتح واتساب"))
        assertEquals(emptyList<String>(), FavoriteCommands.remove(favorites, "افتح واتساب"))
    }

    @Test
    fun duplicateRejectedWithTolerantArabicMatching() {
        val favorites = listOf("افتح الخصوصية")
        // ة/ه والإملاء المتسامح: نفس الأمر لا يُثبّت مرتين.
        assertEquals(
            FavoriteCommands.AddResult.Duplicate,
            FavoriteCommands.add(favorites, "افتح الخصوصيه")
        )
        assertTrue(FavoriteCommands.isFavorite(favorites, "  افتح الخصوصيه  "))
    }

    @Test
    fun fullListRejectedWithHonestMessage() {
        val favorites = (1..FavoriteCommands.MAX_FAVORITES).map { "أمر رقم $it" }
        val result = FavoriteCommands.add(favorites, "أمر جديد")
        assertEquals(FavoriteCommands.AddResult.Full, result)
        assertTrue(FavoriteCommands.addMessageAr(result).contains("ممتلئة"))
    }

    @Test
    fun blankAndTooLongRejected() {
        assertEquals(
            FavoriteCommands.AddResult.Invalid,
            FavoriteCommands.add(emptyList(), "   ")
        )
        assertEquals(
            FavoriteCommands.AddResult.Invalid,
            FavoriteCommands.add(
                emptyList(), "ا".repeat(FavoriteCommands.MAX_COMMAND_LENGTH + 1)
            )
        )
    }

    @Test
    fun secretsScrubbedAtSaveAndDisplay() {
        val result = FavoriteCommands.add(
            emptyList(), "ابعث إلى ali@example.com أن الاجتماع تأجل"
        )
        val favorites = (result as FavoriteCommands.AddResult.Added).favorites
        assertFalse(favorites.single().contains("ali@example.com"))
        assertTrue(favorites.single().contains("[بريد-محذوف]"))
        // تنقية العرض أيضًا: نص خام قديم لا يعرض بريدًا.
        assertFalse(FavoriteCommands.clean("راسل ali@example.com").contains("@"))
    }

    @Test
    fun serializeDeserializeAndCorruptStored() {
        val favorites = listOf("افتح واتساب", "لخّص يومي")
        assertEquals(
            favorites,
            FavoriteCommands.deserialize(FavoriteCommands.serialize(favorites))
        )
        assertEquals(emptyList<String>(), FavoriteCommands.deserialize(null))
        assertEquals(emptyList<String>(), FavoriteCommands.deserialize("ليس json"))
        // مكررات في المخزّن تُصفّى عند القراءة.
        assertEquals(
            listOf("افتح واتساب"),
            FavoriteCommands.deserialize("[\"افتح واتساب\",\"افتح واتساب\"]")
        )
    }

    @Test
    fun preferencesStorageRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ChatUiPreferences(context)
        prefs.saveFavoriteCommands(listOf("افتح واتساب", "اعرض مهامي"))
        assertEquals(listOf("افتح واتساب", "اعرض مهامي"), prefs.favoriteCommands())
        prefs.saveFavoriteCommands(emptyList())
        assertEquals(emptyList<String>(), prefs.favoriteCommands())
    }

    @Test
    fun conversationSearchFiltersWithTolerantArabicAndHonestCount() {
        val messages = listOf(
            "افتح واتساب وابعث لمعاذ",
            "تم إرسال الرسالة",
            "افتح الخصوصية في الإعدادات",
            "الاجتماع تأجل لبكرة"
        )
        // استعلام فارغ = المحادثة كاملة.
        assertEquals(messages, filterByArabicQuery(messages, "") { it })
        assertEquals(messages, filterByArabicQuery(messages, "  ") { it })
        // ة/ه متسامحة، والعدّاد هو حجم الناتج نفسه.
        val privacy = filterByArabicQuery(messages, "خصوصيه") { it }
        assertEquals(listOf("افتح الخصوصية في الإعدادات"), privacy)
        // كل كلمات الاستعلام يجب أن تظهر.
        assertEquals(
            listOf("افتح واتساب وابعث لمعاذ"),
            filterByArabicQuery(messages, "افتح واتساب") { it }
        )
        // لا مطابقة = قائمة فارغة (حالة فراغ عربية في الواجهة).
        assertTrue(filterByArabicQuery(messages, "يوتيوب") { it }.isEmpty())
    }
}
