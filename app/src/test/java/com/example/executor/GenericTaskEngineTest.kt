package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * وكيل الهاتف v1.0.23 — اختبارات النواة الحتمية للمنفّذ العام.
 * كود خالص Kotlin بلا أندرويد (kotlinc + JUnit) — نفس نمط NightDatesTest.
 * لا تُختبر هنا السائقان (PlayStoreDriver / GameTaskDriver) ولا ViewModel:
 * يحتاجان خدمة إمكانية الوصول وجهازاً — دليلهما سير عمل الإصدار ثم
 * اختبار علي على هاتفه.
 */
class GenericTaskEngineTest {

    // ---- ثوابت المهمة ----

    @Test
    fun `max steps is 10 per research recommendation`() {
        assertEquals(10, GenericTaskConfig.MAX_STEPS)
    }

    @Test
    fun `install timeout is 10 minutes for slow network`() {
        assertEquals(10 * 60 * 1000L, GenericTaskConfig.INSTALL_TIMEOUT_MS)
    }

    @Test
    fun `agentic install tap is ON per Ali Q4(a) decision`() {
        // قرار علي 2026-12-04 (~15:30، Q4(a)): الوكيل ينقر زر «تثبيت»
        // بنفسه بعد موافقة علي على التطبيق المحدد — والبوابة لكل تطبيق
        // على حدة (isInstallTapAllowedFor) ترفض النقر لتطبيق غير
        // الموافَق عليه. حوار الموافقة نفسه يبقى إلزامياً في الحالتين.
        assertTrue(GenericTaskConfig.AGENTIC_INSTALL_TAP_ENABLED)
    }

    // ---- خطة التثبيت الحتمية ----

    @Test
    fun `default install plan has agent tap step per Ali Q4(a) decision`() {
        val plan = buildInstallPlan(InstallTarget("واتساب", "com.whatsapp"))
        val text = plan.toDisplayTextAr()
        assertTrue(text.contains("النقر على زر «تثبيت» في المتجر"))
        assertFalse(text.contains("اضغط زر «تثبيت» بنفسك"))
        assertTrue(text.contains("الوكيل لا يشتري"))
        assertEquals(4, plan.steps.size)
    }

    @Test
    fun `install plan shows package when known and honest unknown when not`() {
        val known = InstallTarget("واتساب", "com.whatsapp")
        assertTrue(known.displayNameAr.contains("com.whatsapp"))
        val unknown = InstallTarget("هذا التطبيق", null)
        assertTrue(unknown.displayNameAr.contains("الحزمة غير معروفة"))
    }

    @Test
    fun `install consent text names the app and the store`() {
        val consent = InstallConsentRequest(
            target = InstallTarget("واتساب", "com.whatsapp"),
            rawCommand = "نزّل تطبيق واتساب",
            sourceAr = "حزمة صريحة"
        )
        assertTrue(consent.consentTextAr.contains("واتساب"))
        assertTrue(consent.consentTextAr.contains("com.whatsapp"))
        assertTrue(consent.consentTextAr.contains("Play Store"))
    }

    @Test
    fun `game task plan has three steps and 10 step limit note`() {
        val plan = buildGameTaskPlan("سباق المعلومات", "ابدأ")
        assertEquals(3, plan.steps.size)
        assertTrue(plan.toDisplayTextAr().contains("ابدأ"))
        assertTrue(plan.toDisplayTextAr().contains("10 خطوات"))
    }

    // ---- كشف شروط التوقف من نصوص الشاشة ----

    @Test
    fun `play protect warning stops immediately`() {
        assertEquals(
            StopRule.PLAY_PROTECT,
            detectStopConditionFromTexts(listOf("تحذير", "هذا التطبيق غير موثوق وقد يكون ضاراً"))
        )
        assertEquals(
            StopRule.PLAY_PROTECT,
            detectStopConditionFromTexts(listOf("Play Protect قد حظر هذا التثبيت"))
        )
    }

    @Test
    fun `paywall stops and never buys`() {
        assertEquals(
            StopRule.PAYWALL,
            detectStopConditionFromTexts(listOf("تأكيد الدفع", "أدخل بطاقة ائتمان"))
        )
        assertEquals(
            StopRule.PAYWALL,
            detectStopConditionFromTexts(listOf("Buy now", "Confirm purchase"))
        )
    }

    @Test
    fun `login wall and captcha stop`() {
        assertEquals(
            StopRule.LOGIN_WALL,
            detectStopConditionFromTexts(listOf("تسجيل الدخول بحساب Google"))
        )
        assertEquals(
            StopRule.CAPTCHA,
            detectStopConditionFromTexts(listOf("أثبت أنك لست روبوتاً"))
        )
    }

    @Test
    fun `clean store page has no stop condition`() {
        assertNull(
            detectStopConditionFromTexts(listOf("واتساب", "تثبيت", "4.5", "تقييمات"))
        )
        assertNull(detectStopConditionFromTexts(emptyList()))
    }

    @Test
    fun `play protect takes priority over paywall when both appear`() {
        assertEquals(
            StopRule.PLAY_PROTECT,
            detectStopConditionFromTexts(listOf("تأكيد الدفع", "تطبيق غير موثوق"))
        )
    }

    // ---- استخراج نتائج البحث ----

    @Test
    fun `extract top three search results skips store chrome`() {
        val texts = listOf(
            "بحث", "واتساب", "WhatsApp LLC", "تثبيت", "4.5",
            "واتساب للأعمال", "تطبيقات مشابهة", "تيليجرام", "إعلانات"
        )
        val results = extractTopSearchResults(texts, limit = 4)
        assertEquals(4, results.size)
        assertEquals("واتساب", results[0])
        assertTrue(results.contains("واتساب للأعمال"))
        assertTrue(results.contains("تيليجرام"))
        // التقييم الرقمي وحده ليس نتيجة.
        assertFalse(results.contains("4.5"))
    }

    @Test
    fun `extract search results returns empty when only chrome`() {
        assertTrue(extractTopSearchResults(listOf("بحث", "تثبيت", "تقييم")).isEmpty())
    }

    // ---- صيغة الحزمة ----

    @Test
    fun `valid package names accepted`() {
        assertTrue(isValidPackageName("com.whatsapp"))
        assertTrue(isValidPackageName("com.aistudio.phoneagent.wakeel"))
        assertTrue(isValidPackageName("com.example.app2"))
    }

    @Test
    fun `invalid package names rejected`() {
        assertFalse(isValidPackageName("واتساب"))
        assertFalse(isValidPackageName("comwhatsapp"))
        assertFalse(isValidPackageName("com. whatsapp"))
        assertFalse(isValidPackageName(""))
        assertFalse(isValidPackageName("com..app"))
    }

    // ---- روابط المتجر ----

    @Test
    fun `play store details and search uris`() {
        assertEquals(
            "market://details?id=com.whatsapp",
            PlayStoreLabels.detailsUri("com.whatsapp")
        )
        assertTrue(PlayStoreLabels.searchUri("واتساب").startsWith("market://search?q="))
        assertTrue(PlayStoreLabels.INSTALL_LABELS.contains("تثبيت"))
        assertTrue(PlayStoreLabels.INSTALL_LABELS.contains("Install"))
        assertTrue(PlayStoreLabels.OPEN_LABELS.contains("فتح"))
    }

    // ---- آلة حالات المهمة ----

    @Test
    fun `machine starts awaiting consent and does nothing without it`() {
        val machine = GenericTaskStateMachine()
        assertEquals(GenericTaskStateMachine.State.AWAITING_CONSENT, machine.currentState)
        val tick = machine.onStepCompleted()
        assertEquals(0, tick.stepsUsed)
        assertFalse(machine.isFinished)
    }

    @Test
    fun `consent granted starts running and decline cancels before any step`() {
        val granted = GenericTaskStateMachine()
        val run = granted.onConsentGranted()
        assertEquals(GenericTaskStateMachine.State.RUNNING, run.state)

        val declined = GenericTaskStateMachine()
        val cancelled = declined.onConsentDeclined()
        assertTrue(declined.isFinished)
        assertEquals(GenericTaskStateMachine.FinishReason.CANCELLED, cancelled.finishReason)
        assertEquals(StopRule.USER_CANCELLED, cancelled.stopRule)
    }

    @Test
    fun `game task starts without separate consent`() {
        val machine = GenericTaskStateMachine()
        val tick = machine.startWithoutSeparateConsent()
        assertEquals(GenericTaskStateMachine.State.RUNNING, tick.state)
    }

    @Test
    fun `max steps stops the machine with the max steps rule`() {
        val machine = GenericTaskStateMachine(maxSteps = 3)
        machine.onConsentGranted()
        machine.onStepCompleted()
        machine.onStepCompleted()
        assertFalse(machine.isFinished)
        val tick = machine.onStepCompleted()
        assertTrue(machine.isFinished)
        assertEquals(GenericTaskStateMachine.FinishReason.STOPPED, tick.finishReason)
        assertEquals(StopRule.MAX_STEPS_REACHED, tick.stopRule)
        assertEquals(3, tick.stepsUsed)
    }

    @Test
    fun `waiting for user tap does not consume steps`() {
        val machine = GenericTaskStateMachine(maxSteps = 2)
        machine.onConsentGranted()
        machine.onStepCompleted()
        val waiting = machine.onWaitingForUser()
        assertEquals(GenericTaskStateMachine.State.WAITING_FOR_USER, waiting.state)
        assertEquals(1, waiting.stepsUsed)
        val resumed = machine.onUserActed()
        assertEquals(GenericTaskStateMachine.State.RUNNING, resumed.state)
        assertEquals(1, resumed.stepsUsed)
    }

    @Test
    fun `stop rule finishes immediately with its message`() {
        val machine = GenericTaskStateMachine()
        machine.onConsentGranted()
        val tick = machine.onStopRule(StopRule.EMPTY_TREE)
        assertTrue(machine.isFinished)
        assertEquals(StopRule.EMPTY_TREE, tick.stopRule)
        assertTrue(tick.stopRule!!.messageAr.contains("لا تعرض أزراراً"))
    }

    @Test
    fun `done finishes and cancel mid run cancels`() {
        val done = GenericTaskStateMachine()
        done.onConsentGranted()
        val doneTick = done.onDone()
        assertEquals(GenericTaskStateMachine.FinishReason.DONE, doneTick.finishReason)
        assertNull(doneTick.stopRule)

        val cancelled = GenericTaskStateMachine()
        cancelled.onConsentGranted()
        cancelled.onStepCompleted()
        val cancelTick = cancelled.onCancelled()
        assertEquals(GenericTaskStateMachine.FinishReason.CANCELLED, cancelTick.finishReason)
        assertEquals(1, cancelTick.stepsUsed)
    }

    @Test
    fun `finished machine ignores further events`() {
        val machine = GenericTaskStateMachine()
        machine.onConsentGranted()
        machine.onDone()
        val tick = machine.onStepCompleted()
        assertEquals(0, tick.stepsUsed)
        assertEquals(GenericTaskStateMachine.FinishReason.DONE, tick.finishReason)
    }

    // ---- التطبيع العربي ----

    @Test
    fun `arabic normalization unifies hamza and alef maksura for matching`() {
        assertEquals(normalizeForTaskMatch("إبدأ"), normalizeForTaskMatch("ابدا"))
        assertTrue(
            screenContainsAny(listOf("اضغط زر إبدأ"), listOf("ابدا"))
        )
        assertNotNull(normalizeForTaskMatch("تثبيت"))
    }

    // ---- FIX ROUND 1 — اختبارات انحدار لعيوب QA (D9–D11) والملاحظات الرخيصة ----
    // كُتبت أولاً على الكود غير المُصلح (فشل متوقع)، ثم أُصلح الكود حتى نجحت.

    /**
     * FIX ROUND 1: بعد تنفيذ `looksInstalledOnStorePage` في النواة صارت
     * هذه الدالة نداءً واحداً إليها — الاختبارات أدناه تختبر الدالة
     * الحقيقية المستخدمة في PlayStoreDriver.waitForInstallCompletion،
     * لا إعادة حساب منسوخة. (قبل الإصلاح كانت هنا إعادة حساب للتعبير
     * القديم — انظر BUILD-REPORT §FIX ROUND 1.)
     */
    private fun looksInstalled(texts: List<String>): Boolean =
        looksInstalledOnStorePage(texts)

    // D9: صفحة تحميل (ترويسة Google Play فقط، بلا زر تثبيت بعد) ليست «مثبّتة».
    @Test
    fun `fix d9 loading page with play header is not installed`() {
        assertFalse(
            looksInstalled(listOf("Google Play", "واتساب", "حول هذا التطبيق"))
        )
    }

    // D9: صفحة تطبيق غير متوافق (بلا زر تثبيت) ليست «مثبّتة».
    @Test
    fun `fix d9 incompatible app page is not installed`() {
        assertFalse(
            looksInstalled(listOf("Google Play", "هذا التطبيق غير متوافق مع جهازك", "لمحة"))
        )
    }

    // D10: صفحة تطبيق مثبّت فعلاً («فتح» + «إلغاء التثبيت») تُكتشف مثبّتة.
    @Test
    fun `fix d10 genuinely installed page is installed`() {
        assertTrue(
            looksInstalled(listOf("Google Play", "واتساب", "فتح", "إلغاء التثبيت"))
        )
    }

    // D9/D10: صفحة قبل التثبيت (زر «تثبيت» ظاهر) ليست مثبّتة.
    @Test
    fun `fix d9 before install page is not installed`() {
        assertFalse(
            looksInstalled(listOf("Google Play", "واتساب", "تثبيت", "4.5"))
        )
    }

    // D9/D10: صفحة أثناء التنزيل («جارٍ التثبيت») ليست مثبّتة.
    @Test
    fun `fix d10 downloading page is not installed`() {
        assertFalse(
            looksInstalled(listOf("Google Play", "واتساب", "جارٍ التثبيت", "إلغاء"))
        )
    }

    // D9: كلمة «Play» لا تنتمي لقائمة زر «فتح» — كانت تطابق ترويسة المتجر.
    @Test
    fun `fix d9 open labels do not contain play header word`() {
        assertFalse(PlayStoreLabels.OPEN_LABELS.contains("Play"))
        assertTrue(PlayStoreLabels.OPEN_LABELS.contains("فتح"))
        assertTrue(PlayStoreLabels.OPEN_LABELS.contains("Open"))
    }

    // D10: المطابقة الدقيقة — «إلغاء التثبيت» و«جارٍ التثبيت» ليستا زر «تثبيت».
    @Test
    fun `fix d10 exact label does not match uninstall or downloading`() {
        assertFalse(screenContainsExactLabel(listOf("إلغاء التثبيت"), PlayStoreLabels.INSTALL_LABELS))
        assertFalse(screenContainsExactLabel(listOf("جارٍ التثبيت"), PlayStoreLabels.INSTALL_LABELS))
        assertFalse(screenContainsExactLabel(listOf("Google Play"), PlayStoreLabels.OPEN_LABELS))
        assertTrue(screenContainsExactLabel(listOf("إلغاء التثبيت"), PlayStoreLabels.UNINSTALL_LABELS))
        assertTrue(screenContainsExactLabel(listOf("فتح"), PlayStoreLabels.OPEN_LABELS))
        assertTrue(screenContainsExactLabel(listOf("تثبيت"), PlayStoreLabels.INSTALL_LABELS))
    }

    // D8: قائمة حظر أزرار الشراء/الدفع/الاشتراك في مهمة اللعبة.
    @Test
    fun `fix d8 purchase and payment button labels are blocked`() {
        for (label in listOf(
            "شراء", "اشترِ", "اشتري", "ادفع", "ادفع الآن", "شراء الآن",
            "اشترك الآن", "اشتراك", "تأكيد الدفع", "تأكيد الشراء",
            "شراء داخل التطبيق", "عمليات شراء", "buy now", "subscribe", "checkout"
        )) {
            assertTrue("expected blocked: $label", isBlockedGameButtonLabel(label))
        }
    }

    @Test
    fun `fix d8 ordinary game buttons are not blocked`() {
        for (label in listOf("ابدأ", "العب", "اجمع", "تشغيل", "تخطَّ", "استمر", "التالي", "start", "play")) {
            assertFalse("expected allowed: $label", isBlockedGameButtonLabel(label))
        }
        assertFalse(isBlockedGameButtonLabel(""))
    }

    // F2 (مراجع): نص نجاح التثبيت يعد بزر الفتح فقط عند معرفة الحزمة.
    @Test
    fun `fix f2 install success message promises open button only with known package`() {
        val withPackage = installSuccessReportAr("واتساب", packageKnown = true)
        assertTrue(withPackage.contains("اضغط على التطبيق أدناه لفتحه"))
        val withoutPackage = installSuccessReportAr("هذا التطبيق", packageKnown = false)
        assertFalse(withoutPackage.contains("اضغط على التطبيق أدناه"))
        assertTrue(withoutPackage.contains("افتحه من المتجر"))
        assertTrue(withoutPackage.contains("تم تثبيت"))
    }

    // D11: onDone() بلا موافقة يُتجاهل — لا إنهاء ناجح قبل التشغيل.
    @Test
    fun `fix d11 onDone without consent is ignored`() {
        val machine = GenericTaskStateMachine()
        val tick = machine.onDone()
        assertEquals(GenericTaskStateMachine.State.AWAITING_CONSENT, tick.state)
        assertFalse(machine.isFinished)
        assertNull(tick.finishReason)
    }

    // D11: onDone() أثناء انتظار فعل المستخدم يُتجاهل أيضاً.
    @Test
    fun `fix d11 onDone while waiting for user is ignored`() {
        val machine = GenericTaskStateMachine()
        machine.onConsentGranted()
        machine.onWaitingForUser()
        val tick = machine.onDone()
        assertEquals(GenericTaskStateMachine.State.WAITING_FOR_USER, tick.state)
        assertFalse(machine.isFinished)
        assertNull(tick.finishReason)
    }

    // N2 (ملاحظة QA غير الحاجبة): سطر عدّاد التنزيلات «1M+ downloads» ليس عنوان تطبيق.
    @Test
    fun `fix n2 downloads count line is filtered from search results`() {
        val results = extractTopSearchResults(listOf("واتساب", "1M+ downloads", "تيليجرام"), limit = 3)
        assertFalse(results.contains("1M+ downloads"))
        assertTrue(results.contains("واتساب"))
        assertTrue(results.contains("تيليجرام"))
    }

    // N4 (ملاحظة QA غير الحاجبة): رابط البحث يرمّز العربية و«%» ترميزاً صحيحاً.
    @Test
    fun `fix n4 search uri percent-encodes arabic and percent`() {
        val arabicUri = PlayStoreLabels.searchUri("واتساب مسنجر")
        assertTrue(arabicUri.startsWith("market://search?q="))
        assertFalse(arabicUri.contains("واتساب"))
        assertEquals("market://search?q=a%26b%3Fc%23d", PlayStoreLabels.searchUri("a&b?c#d"))
        assertTrue(PlayStoreLabels.searchUri("100%").contains("%25"))
    }

    // N6 (ملاحظة QA غير الحاجبة): رسالتا CAPTCHA وEMPTY_TREE بلا مصطلحات لاتينية.
    @Test
    fun `fix n6 stop rule messages have no latin terms for captcha and empty tree`() {
        assertFalse(StopRule.CAPTCHA.messageAr.contains("CAPTCHA"))
        assertFalse(StopRule.EMPTY_TREE.messageAr.contains("Unity"))
        assertFalse(StopRule.EMPTY_TREE.messageAr.contains("Canvas"))
        assertTrue(StopRule.CAPTCHA.messageAr.contains("تحقق بشري"))
        assertTrue(StopRule.EMPTY_TREE.messageAr.contains("لا تعرض أزراراً"))
    }
}
