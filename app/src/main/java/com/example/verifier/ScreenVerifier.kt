package com.example.verifier

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import com.example.data.ai.GeminiRepository
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.ScreenSnapshot
import com.example.model.ScreenVerificationResult
import com.example.model.StepActionType
import com.example.model.StepStatus
import com.example.model.StepVerificationStatus
import com.example.model.brightnessSystemToPercent
import com.example.model.parseBrightnessDelta
import com.example.model.parseBrightnessPercent
import com.example.model.parseRingerMode
import com.example.model.ringerModeLabelAr
import com.example.organizer.InstalledAppInfo
import com.example.service.ScreenStateBridge

data class PreExecutionCheck(
    val allowed: Boolean,
    val verificationStatus: StepVerificationStatus,
    val reasonAr: String,
    val matchedApp: InstalledAppInfo? = null
)

class ScreenVerifier(
    private val context: Context,
    private val geminiRepository: GeminiRepository
) {
    companion object {
        const val MSG_ELEMENT_NOT_FOUND = "لم أجد هذا العنصر على الشاشة، لن أخترع خطوة غير موجودة — " +
            "افتح الشاشة المقصودة أو صِف العنصر بكلمات أخرى وأعد الأمر"
        private val PHONE_NUMBER_REGEX = Regex("""\+?\d[\d\s\-]{5,}\d""")
    }

    /**
     * فحص الخطة المولدة من Gemini ضد الواقع الفعلي (PackageManager + مدخلات المستخدم + الشاشة الحالية)
     * لمنع أي هلوسة في أسماء التطبيقات أو الأرقام.
     */
    fun groundPlanAgainstReality(
        plan: AgentPlan,
        installedApps: List<InstalledAppInfo>
    ): AgentPlan {
        val warnings = mutableListOf<String>()
        val commandDigits = extractDigitSequences(plan.originalCommand)

        val groundedSteps = plan.steps.map { step ->
            var updated = step

            // التحقق من عدم اختراع أرقام هواتف في خطوات المراسلة
            if (step.actionType == StepActionType.SEND_MESSAGE) {
                val stepNumbers = extractDigitSequences(step.targetQueryOrText + " " + step.descriptionAr)
                val inventedNumbers = stepNumbers.filter { num ->
                    num.length >= 6 && commandDigits.none { it.contains(num) || num.contains(it) }
                }
                if (inventedNumbers.isNotEmpty()) {
                    warnings.add("تم رصد رقم غير موجود في طلبك الأصلي (${inventedNumbers.joinToString("، ")})؛ سيُترك المستلم لاختيارك اليدوي.")
                    updated = updated.copy(
                        requiresApproval = true,
                        safetyReasonAr = "تنبيه تحقق: تم منع استخدام رقم غير مذكور في طلبك؛ يرجى اختيار جهة الاتصال بنفسك.",
                        verificationResultAr = "تم حجب رقم غير موثق من خطة الذكاء الاصطناعي."
                    )
                }
            }

            // مطابقة اسم التطبيق مع PackageManager الفعلي
            // (تشمل OPEN_APP_INFO v1.0.18: التطبيق المستهدف في خطوة معلومات
            // التطبيق يُطابَق أيضاً، فلا يُفتح باسم مخترع.)
            if (step.actionType == StepActionType.OPEN_APP ||
                step.actionType == StepActionType.OPEN_APP_INFO ||
                (step.actionType == StepActionType.SEARCH_IN_APP && step.targetAppName.isNotBlank())
            ) {
                val realApp = matchRealInstalledApp(step.targetAppName, installedApps)
                if (realApp != null) {
                    updated = updated.copy(
                        targetAppName = realApp.label,
                        verifiedAppPackage = realApp.packageName
                    )
                } else if (step.actionType == StepActionType.OPEN_APP) {
                    warnings.add("التطبيق «${step.targetAppName}» غير موجود بين التطبيقات المثبتة فعلياً على جهازك.")
                    updated = updated.copy(
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        verificationResultAr = MSG_ELEMENT_NOT_FOUND
                    )
                }
            }

            updated
        }

        return plan.copy(
            steps = groundedSteps,
            hallucinationWarnings = warnings
        )
    }

    /**
     * طبقة التحقق الإجبارية قبل تنفيذ أي خطوة:
     * لا تُنفّذ الخطوة إلا بعد قراءة الشاشة الفعلية أو التحقق من PackageManager.
     */
    fun verifyBeforeStep(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>
    ): PreExecutionCheck {
        val snapshot = ScreenStateBridge.getService()?.captureCurrentScreen()
            ?: ScreenStateBridge.latestSnapshot.value

        if (snapshot?.hasSensitiveSecurityField == true) {
            return PreExecutionCheck(
                allowed = false,
                verificationStatus = StepVerificationStatus.VERIFICATION_FAILED,
                reasonAr = "توقف التنفيذ لحماية أمانك: الشاشة الحالية تحتوي على حقل كلمة مرور أو بصمة أو دفع."
            )
        }

        return when (step.actionType) {
            StepActionType.OPEN_APP -> {
                val realApp = matchRealInstalledApp(step.targetAppName, installedApps)
                if (realApp == null) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (التطبيق «${step.targetAppName}» غير مثبت فعلياً في PackageManager)."
                    )
                } else {
                    val gameGate = com.example.game.GameAccessGate.checkBeforeOpeningApp(
                        context = context,
                        packageName = realApp.packageName,
                        label = realApp.label,
                        knownFolder = realApp.folder
                    )
                    if (!gameGate.allowed) {
                        PreExecutionCheck(
                            allowed = false,
                            verificationStatus = StepVerificationStatus.VERIFICATION_FAILED,
                            reasonAr = gameGate.explanationAr,
                            matchedApp = realApp
                        )
                    } else {
                        PreExecutionCheck(
                            allowed = true,
                            verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                            reasonAr = "تم التحقق من وجود «${realApp.label}» في التطبيقات المثبتة.",
                            matchedApp = realApp
                        )
                    }
                }
            }

            StepActionType.TAP_ELEMENT,
            StepActionType.LONG_PRESS -> {
                if (snapshot == null) {
                    return PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (تعذر قراءة الشاشة؛ فعّل خدمة إمكانية الوصول أولاً)."
                    )
                }
                val query = step.targetQueryOrText.trim()
                // v1.0.30 (R3): استدعاء بالرقم — يُحلّ الرقم إلى عنصر
                // من شجرة طازجة وقت التنفيذ مع فحص مطابقة التسمية
                // (targetLabelAr)، فالفحص المسبق هنا يكتفي بوجود شاشة
                // مقروءة؛ الرفض عند تغيّر الشاشة يكون في المنفّذ.
                if (query.startsWith("index:")) {
                    return PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "نقرة بالرقم — تُحلّ من شجرة طازجة وقت التنفيذ مع فحص التسمية."
                    )
                }
                val found = query.isNotBlank() && (
                    snapshot.clickableLabels.any { it.contains(query, ignoreCase = true) } ||
                        snapshot.visibleTexts.any { it.contains(query, ignoreCase = true) }
                    )
                if (!found) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (العنصر المطلوب: «$query» غير موجود في عناصر الشاشة المقروءة)."
                    )
                } else {
                    PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "تم العثور على الزر «$query» فعلياً على الشاشة."
                    )
                }
            }

            StepActionType.INPUT_TEXT -> {
                if (snapshot == null) {
                    return PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (تعذر قراءة حقول الإدخال؛ فعّل خدمة إمكانية الوصول)."
                    )
                }
                if (snapshot.editableHints.isEmpty()) {
                    return PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (لا يوجد أي حقل إدخال نصي فعلي على الشاشة الحالية)."
                    )
                }
                PreExecutionCheck(
                    allowed = true,
                    verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                    reasonAr = "تم التحقق من وجود حقل إدخال نصي فعلي على الشاشة."
                )
            }

            StepActionType.SEARCH_IN_APP -> {
                val realApp = matchRealInstalledApp(step.targetAppName, installedApps)
                val officialSearchIntent = if (realApp != null) {
                    Intent(Intent.ACTION_SEARCH).apply { setPackage(realApp.packageName) }
                        .resolveActivity(context.packageManager) != null
                } else false

                val hasRealSearchNode = snapshot != null && (
                    snapshot.editableHints.isNotEmpty() ||
                        snapshot.clickableLabels.any {
                            it.contains("بحث", ignoreCase = true) || it.contains("search", ignoreCase = true)
                        }
                    )

                if (!officialSearchIntent && !hasRealSearchNode) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (لا يوجد عنصر بحث على الشاشة ولا يدعم التطبيق البحث الرسمي)."
                    )
                } else {
                    PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "تم التحقق من توفر واجهة البحث الفعلية.",
                        matchedApp = realApp
                    )
                }
            }

            StepActionType.SCROLL_SCREEN,
            StepActionType.SWIPE,
            StepActionType.TAP_AT,
            StepActionType.DRAG_AT,
            StepActionType.SCROLL_SEARCH,
            StepActionType.PRESS_ENTER,
            StepActionType.OPEN_RECENTS,
            StepActionType.OPEN_NOTIFICATIONS,
            StepActionType.PRESS_HOME,
            StepActionType.PRESS_BACK,
            StepActionType.READ_SCREEN_AND_SUMMARIZE,
            StepActionType.WAIT_AND_VERIFY -> {
                if (snapshot == null) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (خدمة إمكانية الوصول مطلوبة لقراءة الشاشة)."
                    )
                } else {
                    PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "تمت قراءة محتوى الشاشة الفعلي (${snapshot.visibleTexts.size} نص)."
                    )
                }
            }

            // تغيير وضع الرنين (v1.0.17): إجراء مباشر قابل للعكس عبر AudioManager —
            // لا يحتاج لقطة شاشة ولا واجهة نظام؛ التحقق الحقيقي بعد التنفيذ بقراءة الوضع.
            StepActionType.SET_RINGER_MODE -> {
                PreExecutionCheck(
                    allowed = true,
                    verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                    reasonAr = "جاهز للتنفيذ المباشر عبر AudioManager."
                )
            }

            // ضبط السطوع مباشرة (v1.0.18): إجراء مباشر عبر Settings.System —
            // التحقق الحقيقي بعد التنفيذ بقراءة القيمة. بلا إذن «تعديل إعدادات
            // النظام» تُرفض الخطوة قبل التنفيذ مع الإرشاد، بدل فشل صامت بعده.
            StepActionType.SET_BRIGHTNESS -> {
                if (!Settings.System.canWrite(context)) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.VERIFICATION_FAILED,
                        reasonAr = "إذن «تعديل إعدادات النظام» غير ممنوح — افتح الإعدادات ← التطبيقات ← وصول خاص ← تعديل إعدادات النظام وفعّله لـ Agent ai."
                    )
                } else {
                    PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "جاهز للتنفيذ المباشر عبر Settings.System."
                    )
                }
            }

            // فتح صفحة معلومات تطبيق (v1.0.18): التطبيق المستهدف يجب أن يكون
            // مثبتاً فعلاً في PackageManager، وإلا رُفضت الخطوة قبل التنفيذ.
            StepActionType.OPEN_APP_INFO -> {
                val realApp = matchRealInstalledApp(step.targetAppName, installedApps)
                if (realApp == null) {
                    PreExecutionCheck(
                        allowed = false,
                        verificationStatus = StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                        reasonAr = "$MSG_ELEMENT_NOT_FOUND (التطبيق «${step.targetAppName}» غير مثبت فعلياً في PackageManager)."
                    )
                } else {
                    PreExecutionCheck(
                        allowed = true,
                        verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        reasonAr = "تم التحقق من وجود «${realApp.label}» في التطبيقات المثبتة.",
                        matchedApp = realApp
                    )
                }
            }

            // 1.0.79: أداة موصّل MCP — لا شاشة تُقرأ قبلها؛
            // التحقق الحقيقي موافقة علي ثم نتيجة الخادم نفسها،
            // وفحص تفعيل الموصّل والأداة يكون في المنفّذ لحظة
            // النداء (قد يعطّلها علي بين القرار والتنفيذ).
            StepActionType.CONNECTOR_TOOL -> {
                PreExecutionCheck(
                    allowed = step.connectorId.isNotBlank() &&
                        step.connectorToolName.isNotBlank(),
                    verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                    reasonAr = "أداة موصّل بموافقتك الصريحة — لا تحقق شاشة قبلها."
                )
            }

            // واجهات النظام الرسمية (منبه، تذكير، رسالة عبر Intent، إعدادات النظام، إجابة صوتية)
            StepActionType.SET_ALARM,
            StepActionType.SET_REMINDER,
            StepActionType.SEND_MESSAGE,
            StepActionType.CHANGE_SETTING,
            StepActionType.SPEAK_ANSWER -> {
                val matchedApp = matchRealInstalledApp(step.targetAppName, installedApps)
                PreExecutionCheck(
                    allowed = true,
                    verificationStatus = StepVerificationStatus.VERIFIED_ON_SCREEN,
                    reasonAr = "جاهز للتنفيذ عبر واجهة أندرويد الرسمية.",
                    matchedApp = matchedApp
                )
            }
        }
    }

    /**
     * التحقق الإجباري بعد تنفيذ الخطوة بمقارنة النتيجة على الشاشة الفعلية.
     */
    suspend fun verifyAfterStep(
        step: AgentPlanStep,
        executed: Boolean,
        executionMessageAr: String,
        preSnapshot: ScreenSnapshot?,
        postSnapshot: ScreenSnapshot?
    ): ScreenVerificationResult {
        if (!executed) {
            return ScreenVerificationResult(
                verified = false,
                status = StepVerificationStatus.VERIFICATION_FAILED,
                explanationAr = executionMessageAr
            )
        }

        // 1.0.79: نتيجة أداة الموصّل هي التحقق نفسه — ردّ
        // الخادم بلا isError. لا شاشة تغيّرت ولا نموذج يُسأل،
        // والنتيجة بيانات غير موثوقة موسومة في رسالتها.
        if (step.actionType == StepActionType.CONNECTOR_TOOL) {
            return ScreenVerificationResult(
                verified = true,
                status = StepVerificationStatus.VERIFIED_ON_SCREEN,
                explanationAr = "ردّ خادم الموصّل بنتيجة بلا خطأ مُبلَّغ."
            )
        }

        // لقطة شاشة جديدة عند الطلب قبل التحقق إذا كانت الخدمة متصلة (F15)
        val effectivePostSnapshot = postSnapshot ?: ScreenStateBridge.getService()?.captureCurrentScreen()?.also {
            ScreenStateBridge.updateSnapshot(it)
        }

        if (effectivePostSnapshot?.hasSensitiveSecurityField == true) {
            return ScreenVerificationResult(
                verified = false,
                status = StepVerificationStatus.VERIFICATION_FAILED,
                explanationAr = "رُصد حقل كلمة مرور أو بصمة أو دفع بعد التنفيذ؛ تم إيقاف المتابعة حفاظاً على أمانك.",
                sensitiveUiDetected = true
            )
        }

        // تحقق مباشر وملموس من الحزمة عند فتح تطبيق
        if (step.actionType == StepActionType.OPEN_APP && effectivePostSnapshot != null && !step.verifiedAppPackage.isNullOrBlank()) {
            if (effectivePostSnapshot.packageName.isNotBlank() &&
                effectivePostSnapshot.packageName != context.packageName &&
                effectivePostSnapshot.packageName != step.verifiedAppPackage
            ) {
                return ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.VERIFICATION_FAILED,
                    explanationAr = "التطبيق المفتوح حالياً (${effectivePostSnapshot.packageName}) لا يطابق التطبيق المطلوب (${step.verifiedAppPackage})."
                )
            }
        }

        // تحقق مباشر من ظهور النص المُدخل على الشاشة الفعلية
        if (step.actionType == StepActionType.INPUT_TEXT && effectivePostSnapshot != null) {
            // Slice 0: tool-called input carries the typed text in
            // inputTextAr and "index:N" in the target — verifying
            // against "index:N" failed every successful tool input.
            val typed = step.inputTextAr.trim().ifBlank {
                step.targetQueryOrText.trim().takeUnless { it.startsWith("index:") }.orEmpty()
            }
            if (typed.isNotBlank() && effectivePostSnapshot.visibleTexts.none { it.contains(typed, ignoreCase = true) }) {
                return ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.VERIFICATION_FAILED,
                    explanationAr = "لم يظهر النص المُدخل «$typed» على الشاشة الفعلية بعد التنفيذ."
                )
            }
        }

        // تحقق مباشر من تسليم الرسالة بعد SEND_MESSAGE (البند 141، v1.0.30)
        // — دالة خالصة أدناه (verifySendMessageReadBack): خطوة مخططة
        // (بلا مستلم) تبقى على سلوك 1.0.29 — الوكيل فتح الواجهة فقط
        // والنص ظاهر فيها؛ خطوة بأداة (بها مستلم — أرسل الوكيل بنفسه
        // بعد موافقتك) تُقرأ حالة التسليم التي يكشفها التطبيق نفسه.
        if (step.actionType == StepActionType.SEND_MESSAGE && effectivePostSnapshot != null) {
            verifySendMessageReadBack(
                body = step.targetQueryOrText.ifBlank { step.descriptionAr },
                visibleTexts = effectivePostSnapshot.visibleTexts,
                contentDescriptions = effectivePostSnapshot.clickableLabels,
                sentByAgent = step.recipientAr.isNotBlank()
            )?.let { return it }
        }

        // تحقق مباشر من وضع الرنين (v1.0.17): يُقرأ من AudioManager ويُقارن
        // بالمطلوب — الشاشة لا تُظهر وضع الرنين، فالحكم من نصها كان سيُفشل
        // خطوة ناجحة. إن لم يُفهم الوضع المطلوب من نص الخطوة يُترك الحكم
        // لتحقق Gemini المعتاد أدناه بدل الفشل المباشر.
        // (F2 — v1.0.18: نص التحليل هنا يطابق المنفذ تماماً — targetQueryOrText
        // + descriptionAr + titleAr — فلا يقع التحقق في UNVERIFIED صادق
        // لمجرد أن Gemini وضع الكلمة في العنوان فقط.)
        if (step.actionType == StepActionType.SET_RINGER_MODE) {
            val expected = parseRingerMode(step.targetQueryOrText + " " + step.descriptionAr + " " + step.titleAr)
            if (expected != null) {
                val actual = (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.ringerMode
                if (actual == expected) {
                    return ScreenVerificationResult(
                        verified = true,
                        status = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        explanationAr = "تم ضبط وضع الرنين على «${ringerModeLabelAr(expected)}» وتأكّدت منه مباشرة من الجهاز."
                    )
                }
                return ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.VERIFICATION_FAILED,
                    explanationAr = "وضع الرنين الحالي «${ringerModeLabelAr(actual ?: -1)}» لا يطابق المطلوب «${ringerModeLabelAr(expected)}»."
                )
            }
        }

        // تحقق مباشر من السطوع (v1.0.18): يُقرأ من Settings.System ويُقارن
        // بالمطلوب — الشاشة لا تُظهر رقم السطوع. النسبة المطلقة فقط تُتحقق
        // مباشرة؛ الرفع/الخفض النسبي يحتاج قيمة ما قبل التنفيذ التي لا يملكها
        // المحقق، فيُترك لتحقق الشاشة المعتاد أدناه (أسوأ حالة UNVERIFIED
        // صادق، لا نجاح كاذب أبداً — والمعالج المحلي المباشر يتحقق من النسبي
        // بنفسه لأنه يعرف القيمة السابقة).
        if (step.actionType == StepActionType.SET_BRIGHTNESS) {
            val text = step.targetQueryOrText + " " + step.descriptionAr + " " + step.titleAr
            val expected = parseBrightnessPercent(text)
            if (expected != null) {
                val actualSystem = runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
                }.getOrNull() ?: -1
                if (actualSystem < 0) {
                    return ScreenVerificationResult(
                        verified = false,
                        status = StepVerificationStatus.UNABLE_TO_VERIFY,
                        explanationAr = "تعذّر قراءة قيمة السطوع الحالية من النظام للتحقق."
                    )
                }
                val actualPercent = brightnessSystemToPercent(actualSystem)
                val expectedClamped = com.example.model.clampBrightnessPercent(expected)
                if (kotlin.math.abs(actualPercent - expectedClamped) <= 3) {
                    return ScreenVerificationResult(
                        verified = true,
                        status = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        explanationAr = "تم ضبط سطوع الشاشة على $actualPercent% وتأكّدت منه مباشرة من النظام."
                    )
                }
                return ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.VERIFICATION_FAILED,
                    explanationAr = "سطوع الشاشة الحالي $actualPercent% لا يطابق المطلوب $expectedClamped%."
                )
            }
            // نسبي: لا تحقق مباشر ممكن هنا — يُترك لتحقق الشاشة أدناه.
            if (parseBrightnessDelta(text) == null) {
                return ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.UNABLE_TO_VERIFY,
                    explanationAr = "لم يُفهم مستوى السطوع المطلوب من نص الخطوة للتحقق."
                )
            }
        }

        // تحقق مباشر من صفحة معلومات التطبيق (v1.0.18): لقطة الشاشة الفعلية
        // يجب أن تُظهر صفحة إعدادات النظام وفيها اسم التطبيق. إن لم تُظهر
        // اللقطة ذلك بوضوح يُترك الحكم لتحقق Gemini المعتاد أدناه بدل الفشل
        // المباشر (قد تكون الصفحة ما زالت تفتح).
        if (step.actionType == StepActionType.OPEN_APP_INFO) {
            val snapshot = effectivePostSnapshot
            if (snapshot != null) {
                val appLabel = step.targetAppName.trim()
                val texts = snapshot.visibleTexts
                val showsAppLabel = appLabel.isNotBlank() &&
                    texts.any { it.contains(appLabel, ignoreCase = true) }
                val isSettingsPage = snapshot.packageName.contains("settings", ignoreCase = true) ||
                    texts.any {
                        it.contains("معلومات التطبيق", ignoreCase = true) ||
                            it.contains("App info", ignoreCase = true)
                    }
                if (showsAppLabel && isSettingsPage) {
                    return ScreenVerificationResult(
                        verified = true,
                        status = StepVerificationStatus.VERIFIED_ON_SCREEN,
                        explanationAr = "صفحة معلومات «$appLabel» ظاهرة فعلاً في الإعدادات."
                    )
                }
            }
        }

        // دون لقطة شاشة فعلية لا يُسجَّل أي إجراء كـ VERIFIED_ON_SCREEN إطلاقاً
        if (effectivePostSnapshot == null) {
            return ScreenVerificationResult(
                verified = false,
                status = StepVerificationStatus.UNABLE_TO_VERIFY,
                explanationAr = "تعذّر التحقق من الشاشة لعدم توفر لقطة شاشة (خدمة إمكانية الوصول غير مفعلة أو لم تصل لقطة بعد)."
            )
        }

        val geminiVerdict = geminiRepository.verifyScreenAfterStep(step, effectivePostSnapshot)
        val finalStatus = when {
            geminiVerdict.sensitiveUiDetected -> StepVerificationStatus.VERIFICATION_FAILED
            geminiVerdict.status == StepVerificationStatus.UNABLE_TO_VERIFY -> StepVerificationStatus.UNABLE_TO_VERIFY
            geminiVerdict.verified -> StepVerificationStatus.VERIFIED_ON_SCREEN
            else -> StepVerificationStatus.VERIFICATION_FAILED
        }
        return geminiVerdict.copy(
            verified = finalStatus == StepVerificationStatus.VERIFIED_ON_SCREEN,
            status = finalStatus
        )
    }

    fun matchRealInstalledApp(
        appNameOrPackage: String,
        installedApps: List<InstalledAppInfo>
    ): InstalledAppInfo? {
        return com.example.organizer.AppNameMatcher.findBestMatch(appNameOrPackage, installedApps)
    }

    private fun extractDigitSequences(text: String): List<String> {
        return PHONE_NUMBER_REGEX.findAll(text)
            .map { it.value.replace(Regex("[\\s\\-]"), "") }
            .toList()
    }
}

/**
 * قراءة تسليم الرسالة بعد SEND_MESSAGE — البند 141، v1.0.30 (كامل).
 *
 * دالة خالصة (تُختبر على JVM). سلوكان حسب مصدر الخطوة:
 * - خطوة مخططة (بلا مستلم): سلوك 1.0.29 — الوكيل فتح واجهة الرسالة
 *   فقط؛ ظهور النص يعني «ظهر نص الرسالة — راجعها وأرسلها بنفسك»،
 *   وغيابه UNABLE_TO_VERIFY صادق. لا ادّعاء إرسال أبداً.
 * - خطوة بأداة (بها مستلم — أرسل الوكيل بنفسه بعد موافقتك):
 *   تُقرأ حالة التسليم التي يكشفها التطبيق نفسه عبر
 *   `detectDeliveryStatus` (علامات واتساب ونحوها): READ / DELIVERED
 *   ادّعاء موثّق؛ SENT_UNVERIFIED صياغة صادقة («نُفذ الإرسال» لا
 *   «تم الإرسال»)؛ NOT_SENT فشل تحقق. الموديل لا يرقّي غير الموثّق
 *   إلى «تم التسليم» أبداً.
 */
internal fun verifySendMessageReadBack(
    body: String,
    visibleTexts: List<String>,
    contentDescriptions: List<String> = emptyList(),
    sentByAgent: Boolean = false
): ScreenVerificationResult? {
    val probe = body.trim().take(40)
    if (probe.isBlank()) return null
    if (!sentByAgent) {
        if (visibleTexts.none { it.contains(probe, ignoreCase = true) }) {
            return ScreenVerificationResult(
                verified = false,
                status = StepVerificationStatus.UNABLE_TO_VERIFY,
                explanationAr = "فُتحت واجهة الرسالة لكن لم أستطع التأكد من ظهور نص الرسالة فيها — راجع النص قبل الإرسال."
            )
        }
        return ScreenVerificationResult(
            verified = true,
            status = StepVerificationStatus.VERIFIED_ON_SCREEN,
            explanationAr = "ظهر نص الرسالة في واجهة الرسالة — راجعها وأرسلها بنفسك."
        )
    }
    return when (detectDeliveryStatus(visibleTexts, contentDescriptions, body)) {
        DeliveryStatus.READ -> ScreenVerificationResult(
            verified = true,
            status = StepVerificationStatus.VERIFIED_ON_SCREEN,
            explanationAr = deliveryStatusReplyAr(DeliveryStatus.READ)
        )
        DeliveryStatus.DELIVERED -> ScreenVerificationResult(
            verified = true,
            status = StepVerificationStatus.VERIFIED_ON_SCREEN,
            explanationAr = deliveryStatusReplyAr(DeliveryStatus.DELIVERED)
        )
        DeliveryStatus.SENT_UNVERIFIED -> ScreenVerificationResult(
            verified = true,
            status = StepVerificationStatus.VERIFIED_ON_SCREEN,
            explanationAr = deliveryStatusReplyAr(DeliveryStatus.SENT_UNVERIFIED)
        )
        DeliveryStatus.NOT_SENT -> ScreenVerificationResult(
            verified = false,
            status = StepVerificationStatus.VERIFICATION_FAILED,
            explanationAr = deliveryStatusReplyAr(DeliveryStatus.NOT_SENT)
        )
    }
}
