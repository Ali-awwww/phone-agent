package com.example.executor

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.1.19 «يفهم عاميتك»: مجموعة قياس ثابتة لأوامر عامية شامية واقعية
 * وتوجيهها الصحيح المتوقع في الموجّه المحلي القابل للاختبار (بلا نموذج
 * حي). القياس توجيهي محلي فقط — فهم النموذج الحي يُقاس على هاتف علي.
 * المجموعة حارس تراجع دائم: أمر عامي جديد يُساء توجيهه يُضاف هنا أولًا.
 */
class DialectRoutingTest {

    private val knownApps = listOf("واتساب", "المعرض", "الكاميرا")

    private data class Case(
        val command: String,
        val expected: Set<String>,
        val note: String
    )

    private fun name(intent: ChatRouteIntent): String =
        intent::class.simpleName ?: intent.toString()

    @Test
    fun levantineDialectCommandsRouteCorrectly() {
        val execute = setOf("ExecuteCommandPlan")
        val chat = setOf("ConversationalChat")
        val cases = listOf(
            // فتح / إرسال / اتصال
            Case("افتحلي الواتس وابعت لأحمد اني تأخرت", execute, "مركّب عامي للنموذج"),
            Case("ابعت لأحمد عالواتس اني وصلت", execute, "ابعت لشخص عالواتس"),
            Case("بدي ابعت رسالة لأحمد اني بالطريق", execute, "بدي + ابعت رسالة"),
            Case("حاكي أحمد وقله اني جاي", setOf("LocalDialPhone", "ExecuteCommandPlan"), "حاكي = اتصل"),
            Case("دق لأحمد", setOf("LocalDialPhone"), "دق لشخص"),
            Case("سكر الواتس", execute, "سكر = أغلق"),
            // إعدادات
            Case("طفي الواي فاي", setOf("LocalToggleWifi"), "طفي = أطفئ (الاتجاه يُفحص أدناه)"),
            Case("شغلي الواي فاي", setOf("LocalToggleWifi"), "شغلي = شغّل"),
            Case("طفي البلوتوث", execute, "بلوتوث للنموذج"),
            Case("علي صوت الموبايل", execute, "علّي الصوت"),
            Case("وطي الصوت شوي", execute, "وطّي الصوت"),
            Case("خفف اضاءة الشاشة", setOf("LocalSetBrightness", "ExecuteCommandPlan"), "إضاءة = سطوع"),
            Case("حط الموبايل صامت", setOf("LocalSetRingerMode"), "حط صامت"),
            Case("خلي الموبايل يهز بس", setOf("LocalSetRingerMode", "ExecuteCommandPlan"), "يهز = اهتزاز"),
            // تذكير / منبه
            Case("فكرني بكرا الساعة 8 اخد الدواء", setOf("CreateTaskOrReminder"), "فكرني = ذكّرني"),
            Case("ذكرني بكرا الصبح بالاجتماع", setOf("CreateTaskOrReminder", "PromptReminderDetails"), "بكرا الصبح"),
            Case("فيقني بكرا عالسبعة", setOf("CreateTaskOrReminder", "PromptReminderDetails"), "فيّقني = أيقظني"),
            Case("صحيني الساعة 7", setOf("CreateTaskOrReminder", "PromptReminderDetails"), "صحّيني = أيقظني"),
            Case("شو عندي تذكيرات بكرا؟", setOf("ListTasksAndReminders"), "شو عندي تذكيرات"),
            Case("الغيلي تذكير الدواء", setOf("CancelTaskOrReminder"), "الغيلي"),
            Case("فكرني كل يوم جمعة بالصلاة", execute, "متكرر عامي للنموذج"),
            // سؤال معلومة / دردشة — لا تنفيذ
            Case("شو يعني بلوتوث؟", chat, "سؤال معنى لا أمر"),
            Case("اشرحلي شو يعني واي فاي", chat, "اشرحلي لا تبديل واي فاي"),
            Case("كيف بشغل الواي فاي؟", chat, "كيف سؤال لا تنفيذ"),
            Case("شو الطقس بكرا؟", chat, "طقس دردشة"),
            Case("ترجملي هالجملة للانكليزي: انا تعبان", chat, "ترجمة دردشة"),
            Case("لخصلي هالمقال عن الذكاء الاصطناعي", chat, "تلخيص دردشة"),
            // عرض / شاشة
            Case("ورجيني تطبيقاتي", setOf("ShowApps"), "ورجيني = أرني"),
            Case("فرجيني شو عندي العاب", setOf("ShowApps"), "فرجيني ألعاب"),
            Case("شو في بشاشتي؟", setOf("ReadScreen"), "شو في بشاشتي"),
            Case("شو طالع عندي عالشاشة؟", setOf("ReadScreen"), "شو طالع عالشاشة"),
            // أفعال شاشة
            Case("اكبس زر الرجوع", execute, "اكبس = اضغط"),
            Case("نزل لتحت شوي", execute, "نزّل لتحت تمرير لا تثبيت"),
            Case("طلع لفوق", execute, "طلّع لفوق تمرير"),
            Case("دورلي عالصور بالمعرض", execute, "دورلي"),
            Case("فتشلي عن ملف العقد", setOf("ExecuteCommandPlan", "FileManagement"), "فتّشلي = ابحث"),
            Case("صور الشاشة", execute, "صوّر الشاشة"),
            Case("كبر خط الشاشة", execute, "كبّر الخط"),
            Case("رجعني للشاشة الرئيسية", execute, "رجّعني للرئيسية"),
            Case("امسحلي كاش الواتساب", setOf("LocalOpenAppInfo"), "امسحلي كاش")
        )
        val failures = cases.mapNotNull { case ->
            val actual = name(ChatIntentRouter.classifyIntentInternal(case.command, knownApps))
            if (actual in case.expected) null
            else "«${case.command}» (${case.note}): توقّع ${case.expected} وجاء $actual"
        }
        val passed = cases.size - failures.size
        assertTrue(
            "توجيه عامي $passed/${cases.size} — الإخفاقات:\n" + failures.joinToString("\n"),
            failures.isEmpty()
        )
    }

    @Test
    fun wifiDialectDirectionIsNotAToggleGuess() {
        val off = ChatIntentRouter.classifyIntentInternal("طفي الواي فاي", knownApps)
        assertTrue(
            "طفي الواي فاي يجب أن يكون إطفاءً صريحًا لا تبديلًا مجهول الاتجاه: $off",
            off is ChatRouteIntent.LocalToggleWifi && off.enableHint == false
        )
        val on = ChatIntentRouter.classifyIntentInternal("شغلي الواي فاي", knownApps)
        assertTrue(
            "شغلي الواي فاي يجب أن يكون تشغيلًا صريحًا: $on",
            on is ChatRouteIntent.LocalToggleWifi && on.enableHint == true
        )
    }
}
