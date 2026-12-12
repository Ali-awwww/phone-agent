package com.example.overlay

import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable

import androidx.core.graphics.toColorInt

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.game.PlaySession
import com.example.game.PlaySubMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TAG = "FloatingControls"

/**
 * وحدة مزامنة حقيقية لإيقاف المهمة مؤقتاً أو تسليم التحكم للمستخدم أو استئنافها.
 */
class AgentExecutionController {
    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isHandedOver = MutableStateFlow(false)
    val isHandedOver: StateFlow<Boolean> = _isHandedOver.asStateFlow()

    fun setPaused(paused: Boolean) {
        _isPaused.value = paused
        if (!paused) {
            _isHandedOver.value = false
        }
    }

    fun setHandedOver(handedOver: Boolean) {
        _isHandedOver.value = handedOver
        _isPaused.value = handedOver
    }

    fun togglePaused(): Boolean {
        val next = !_isPaused.value
        _isPaused.value = next
        if (!next) {
            _isHandedOver.value = false
        }
        return next
    }

    fun reset() {
        _isPaused.value = false
        _isHandedOver.value = false
    }

    suspend fun awaitIfPaused() {
        currentCoroutineContext().ensureActive()
        if (_isPaused.value) {
            _isPaused.first { !it }
        }
        currentCoroutineContext().ensureActive()
    }

    suspend fun delayRespectingPause(totalMs: Long) {
        var remaining = totalMs.coerceAtLeast(0L)
        val slice = 150L
        while (remaining > 0L) {
            awaitIfPaused()
            val step = minOf(remaining, slice)
            delay(step)
            remaining -= step
        }
        awaitIfPaused()
    }
}

interface FloatingControlCallbacks {
    fun onStopImmediately()
    fun onTogglePause()
    fun onTakeOverByUser()
    fun onResumeAgent() {}
    fun onMiniChatSubmit(command: String) {}
    fun onMiniChatMicClick() {}
    fun onApproveSensitiveAction(approved: Boolean) {}
    // v1.0.31 (N7): تبديل وضع اللعب الفرعي من شريط الدردشة المصغّر.
    fun onPlaySubModeSelected(mode: PlaySubMode) {}
}

enum class FloatingOverlayMode {
    PILL,
    BUBBLE,
    MINI_CHAT
}

/**
 * سطح التحكم العائم بنمط iPhone (يُعرض فقط عندما يكون التطبيق المستهدف خارج حزمة Agent ai):
 * 1) وضع الحبّة (Pill): كبسولة أفقية واحدة مستديرة داكنة شبه شفافة (~72% + تمويه Blur على أندرويد 12+)
 *    تحتوي باتجاه RTL على نص الحالة الأبيض مع نقاط متحركة، ثم 3 أزرار دائرية 40dp
 *    (إيقاف مؤقت رمادي داكن، إيقاف أحمر مصمت، يد/تسليم رمادي داكن).
 * 2) وضع الفقاعة (Bubble): فقاعة دائرية 56dp على حافة الشاشة مع أيقونة الوكيل (وزر «استئناف الوكيل» عند التسليم).
 * 3) شريط الدردشة المصغّر (Mini Chat Bar): صف رد الوكيل + صف الإدخال (حقل نص + ميكروفون + إرسال بتيل #14B8A6)
 *    مع إبقاء أزرار التحكم الثلاثة المصغّرة في أعلى الشريط.
 */
class AgentFloatingControlManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var rootView: OutsideTouchLinearLayout? = null
    private var pillContainer: LinearLayout? = null
    private var bubbleRow: LinearLayout? = null
    private var miniChatContainer: LinearLayout? = null

    private var statusTextView: TextView? = null
    private var baseStatusAr: String = "يفكر في الحركة التالية"
    private var isPausedState: Boolean = false
    private var isHandedOverState: Boolean = false
    private var isHostVisible: Boolean = true
    private var currentMode: FloatingOverlayMode = FloatingOverlayMode.PILL

    // أزرار الحبّة
    private var pillPauseBtn: ImageButton? = null
    private var pillStopBtn: ImageButton? = null
    private var pillHandBtn: ImageButton? = null

    // 1.1.3: شارة «مين ماسك التحكم» الدائمة في الحبّة + عناصر فقاعة
    // التسليم (شارة + إيقاف فوري بجانب الاستئناف).
    private var controlChipView: TextView? = null
    private var bubbleControlLabel: TextView? = null
    private var bubbleStopBtn: ImageButton? = null
    private var miniTitleView: TextView? = null

    // عناصر الفقاعة
    private var bubbleImageBtn: ImageButton? = null
    private var bubbleResumeBtn: TextView? = null

    // عناصر شريط الدردشة المصغّر
    private var miniPauseBtn: ImageButton? = null
    private var miniStopBtn: ImageButton? = null
    private var miniHandBtn: ImageButton? = null
    private var miniCloseBtn: ImageButton? = null
    private var miniReplyBubble: TextView? = null
    // v1.0.35 fix round (D6): تلميح صغير بأن رد الشريط المصغّر قابل للتوسيع بالضغط.
    private var miniExpandHint: TextView? = null
    private var miniRetryBtn: TextView? = null
    private var miniInputEditText: EditText? = null
    private var miniMicBtn: ImageButton? = null
    private var miniSendBtn: ImageButton? = null
    // v1.0.31 (N7): الوضع الفرعي الحالي + شرائح المبدّل.
    private var currentPlaySubMode: PlaySubMode = PlaySubMode.DEFAULT
    private var subModeChipViews: List<Pair<PlaySubMode, TextView>> = emptyList()

    // بطاقة الموافقة العائمة على الإجراءات الحساسة فوق التطبيقات الخارجية
    private var approvalContainer: LinearLayout? = null
    private var approvalDetailTextView: TextView? = null
    private var previousModeBeforeApproval: FloatingOverlayMode? = null

    private var layoutParams: WindowManager.LayoutParams? = null
    private var activeCallbacks: FloatingControlCallbacks? = null

    // v1.0.29 (arrow): السهم المرئي للتنفيذ — نافذة مستقلة على نفس
    // WindowManager (نفس آلية TYPE_APPLICATION_OVERLAY، لا نظام
    // تراكب ثانٍ). لا تلمس شيئاً أبداً (FLAG_NOT_TOUCHABLE).
    private var arrowView: LinearLayout? = null
    private var arrowLabelTextView: TextView? = null
    private var arrowGraphic: ExecutionArrowView? = null
    private var arrowParams: WindowManager.LayoutParams? = null
    private var arrowAnimator: ValueAnimator? = null
    private var arrowCurrentX: Int = 0
    private var arrowCurrentY: Int = 0
    private var arrowPointsDown: Boolean = true
    private var arrowVisible: Boolean = false

    // Slice 1 / play-mode لعب-1 foundations: tap flash + swipe trace
    // on a full-screen NOT_TOUCHABLE canvas, and a who-controls
    // indicator («الوكيل يتحكم» / «أنت تتحكم») prefixed to the arrow
    // label and pill status so Ali always knows whose hand it is.
    private var traceView: TapTraceView? = null
    private var agentControls: Boolean = true

    fun whoControlsLabelAr(): String =
        if (agentControls) "الوكيل يتحكم" else "أنت تتحكم"

    /**
     * 1.1.3: شارة تحكم دائمة لا يطغى عليها نص الخطوة — لونها يتبدل
     * مع الماسك (أخضر مزرق للوكيل، كهرماني لعلي، رمادي للإيقاف)
     * ووصفها لقارئ الشاشة يشرح كيف يبدّل أو يوقف من هذه الحالة.
     */
    private fun refreshControlChip() {
        val holder = PlaySession.controlHolder(
            handedOver = isHandedOverState || !agentControls,
            paused = isPausedState
        )
        val chipAr = PlaySession.controlChipAr(holder)
        val bgHex = when (holder) {
            PlaySession.ControlHolder.AGENT -> "#14B8A6"
            PlaySession.ControlHolder.USER -> "#F59E0B"
            PlaySession.ControlHolder.PAUSED -> "#48484A"
        }
        controlChipView?.apply {
            text = PlaySession.controlChipShortAr(holder)
            contentDescription = PlaySession.controlHintAr(holder)
            background = GradientDrawable().apply {
                setColor(bgHex.toColorInt())
                cornerRadius = dp(14).toFloat()
            }
            setTextColor(
                if (holder == PlaySession.ControlHolder.PAUSED) Color.WHITE
                else "#04211D".toColorInt()
            )
        }
        bubbleControlLabel?.apply {
            text = chipAr
            contentDescription = PlaySession.controlHintAr(holder)
        }
        miniTitleView?.text = context.getString(
            R.string.mini_title_with_holder,
            context.getString(R.string.app_name),
            chipAr
        )
    }

    suspend fun setWhoControls(agent: Boolean) {
        withContext(Dispatchers.Main) {
            agentControls = agent
            if (!agent) hideArrowViewInternal()
            updateStatusInternal(
                if (agent) "الوكيل يتحكم — ينفّذ" else "أنت تتحكم — الوكيل متوقف",
                isPaused = !agent
            )
        }
    }

    private fun ensureTraceView(): TapTraceView? {
        if (!Settings.canDrawOverlays(context)) return null
        traceView?.let { return it }
        val wm = windowManager
            ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                ?.also { windowManager = it }
            ?: return null
        val view = TapTraceView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        return runCatching {
            wm.addView(view, params)
            traceView = view
            view
        }.getOrNull()
    }

    /** Ring flash at the tap point, synced with the gesture. */
    suspend fun flashTapAt(xRatio: Float, yRatio: Float) {
        withContext(Dispatchers.Main) {
            val dm = context.resources.displayMetrics
            ensureTraceView()?.flash(
                dm.widthPixels * xRatio.coerceIn(0f, 1f),
                dm.heightPixels * yRatio.coerceIn(0f, 1f)
            )
        }
    }

    /** Line tracing a swipe/drag path while it happens. */
    suspend fun traceSwipe(
        fromXRatio: Float, fromYRatio: Float,
        toXRatio: Float, toYRatio: Float
    ) {
        withContext(Dispatchers.Main) {
            val dm = context.resources.displayMetrics
            ensureTraceView()?.trace(
                dm.widthPixels * fromXRatio.coerceIn(0f, 1f),
                dm.heightPixels * fromYRatio.coerceIn(0f, 1f),
                dm.widthPixels * toXRatio.coerceIn(0f, 1f),
                dm.heightPixels * toYRatio.coerceIn(0f, 1f)
            )
        }
    }

    suspend fun hideTapTrace() {
        withContext(Dispatchers.Main) {
            traceView?.let { runCatching { windowManager?.removeView(it) } }
            traceView = null
        }
    }

    private var dotStep = 0
    private val dotAnimator = object : Runnable {
        override fun run() {
            if (rootView != null && !isPausedState && currentMode == FloatingOverlayMode.PILL && isHostVisible) {
                dotStep = (dotStep + 1) % 4
                val dots = when (dotStep) {
                    1 -> "."
                    2 -> ".."
                    3 -> "..."
                    else -> "…"
                }
                statusTextView?.text = context.getString(
                    R.string.overlay_status_dots, baseStatusAr.trimEnd('.', '…'), dots
                )
            }
            mainHandler.postDelayed(this, 450L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    suspend fun show(
        initialStatusAr: String,
        isPaused: Boolean,
        callbacks: FloatingControlCallbacks
    ): Boolean {
        if (!Settings.canDrawOverlays(context)) {
            Log.w(TAG, "Cannot show floating controls: SYSTEM_ALERT_WINDOW permission not granted.")
            return false
        }
        return withContext(Dispatchers.Main) {
            try {
                activeCallbacks = callbacks
                baseStatusAr = initialStatusAr.ifBlank { "يفكر في الحركة التالية" }
                isPausedState = isPaused

                if (rootView != null) {
                    isHostVisible = true
                    rootView?.visibility = View.VISIBLE
                    updateStatusInternal(baseStatusAr, isPaused)
                    return@withContext true
                }

                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                    ?: return@withContext false
                windowManager = wm
                isHostVisible = true
                currentMode = FloatingOverlayMode.PILL

                val screenWidthPx = context.resources.displayMetrics.widthPixels
                val pillWidthPx = minOf(screenWidthPx - dp(24), dp(370))

                val root = OutsideTouchLinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    onOutsideTouch = {
                        // لا تطوِ اللوحة عند لمس التطبيق الخارجي في وضع MINI_CHAT
                    }
                }

                // 1) الحبّة الأفقية (Pill)
                val pill = buildPillView(pillWidthPx, callbacks)
                pillContainer = pill

                // 2) الفقاعة الدائرية 56dp + زر «استئناف الوكيل» عند التسليم
                val bubble = buildBubbleRow(callbacks)
                bubble.visibility = View.GONE
                bubbleRow = bubble

                // 3) شريط الأوامر المصغّر للدردشة (Mini Chat Bar)
                val miniChat = buildMiniChatBar(pillWidthPx, callbacks)
                miniChat.visibility = View.GONE
                miniChatContainer = miniChat

                // 4) بطاقة الموافقة العائمة للإجراءات الحساسة
                val approvalCard = buildApprovalPromptCard(pillWidthPx, callbacks)
                approvalCard.visibility = View.GONE
                approvalContainer = approvalCard

                root.addView(pill)
                root.addView(bubble)
                root.addView(miniChat)
                root.addView(approvalCard)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    baseNonFocusableFlags(),
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    x = 0
                    y = getBottomNavClearancePx()
                }
                layoutParams = params

                attachDragAndTapListener(
                    target = pill,
                    params = params,
                    wm = wm,
                    snapToHorizontalEdge = false
                ) {
                    switchModeInternal(FloatingOverlayMode.MINI_CHAT)
                }

                attachDragAndTapListener(
                    target = bubbleImageBtn!!,
                    params = params,
                    wm = wm,
                    snapToHorizontalEdge = true,
                    onLongPress = {
                        switchModeInternal(FloatingOverlayMode.MINI_CHAT)
                    }
                ) {
                    switchModeInternal(FloatingOverlayMode.PILL)
                }

                wm.addView(root, params)
                rootView = root
                updateStatusInternal(baseStatusAr, isPaused)

                mainHandler.removeCallbacks(dotAnimator)
                mainHandler.postDelayed(dotAnimator, 450L)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to attach floating control panel", e)
                false
            }
        }
    }

    private fun buildPillView(
        widthPx: Int,
        callbacks: FloatingControlCallbacks
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            minimumWidth = widthPx
            setPadding(dp(12), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.argb(184, 20, 20, 24)) // ~72% عتامة داكنة
                cornerRadius = dp(32).toFloat()
                setStroke(dp(1), Color.argb(48, 255, 255, 255))
            }

            // زر صغير في بداية الحبّة لفتح شريط الدردشة المصغّر
            val chatTrigger = createCircularIconButton(
                sizeDp = 34,
                bgColor = Color.argb(65, 255, 255, 255),
                iconRes = R.drawable.ic_pill_chat,
                contentDesc = "فتح شريط أوامر الدردشة المصغّر"
            ) {
                switchModeInternal(FloatingOverlayMode.MINI_CHAT)
            }
            addView(
                chatTrigger,
                LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    marginEnd = dp(8)
                }
            )

            // 1.1.3: شارة مين ماسك التحكم — دائمة، لا يغطيها نص الخطوة.
            val controlChip = TextView(context).apply {
                text = PlaySession.controlChipShortAr(PlaySession.ControlHolder.AGENT)
                contentDescription = PlaySession.controlHintAr(PlaySession.ControlHolder.AGENT)
                setTextColor("#04211D".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                minHeight = dp(28)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = GradientDrawable().apply {
                    setColor("#14B8A6".toColorInt())
                    cornerRadius = dp(14).toFloat()
                }
            }
            controlChipView = controlChip
            addView(
                controlChip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
            )

            val statusTv = TextView(context).apply {
                text = "يفكر في الحركة التالية…"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                textDirection = View.TEXT_DIRECTION_RTL
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            statusTextView = statusTv
            addView(
                statusTv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            )

            // 3 أزرار دائرية 48dp (هدف لمس كامل 1.0.76) (إيقاف مؤقت رمادي داكن، إيقاف أحمر مصمت، يد/تسليم رمادي داكن)
            val pauseBtn = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#3A3A3C".toColorInt(),
                iconRes = R.drawable.ic_pill_pause,
                contentDesc = "إيقاف مؤقت"
            ) {
                callbacks.onTogglePause()
            }
            pillPauseBtn = pauseBtn

            val stopBtn = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#FF3B30".toColorInt(),
                iconRes = R.drawable.ic_pill_stop,
                contentDesc = "إيقاف"
            ) {
                callbacks.onStopImmediately()
            }
            pillStopBtn = stopBtn

            val handBtn = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#3A3A3C".toColorInt(),
                iconRes = R.drawable.ic_pill_hand,
                contentDesc = "أكمل بنفسي"
            ) {
                callbacks.onTakeOverByUser()
            }
            pillHandBtn = handBtn

            addView(pauseBtn, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(6) })
            addView(stopBtn, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(6) })
            addView(handBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
    }

    private fun buildBubbleRow(callbacks: FloatingControlCallbacks): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL

            val avatarBtn = ImageButton(context).apply {
                contentDescription = "إعادة فتح شريط الوكيل"
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding(dp(4), dp(4), dp(4), dp(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(220, 24, 24, 28))
                    setStroke(dp(2), "#0A84FF".toColorInt())
                }
                val circularBitmap = createCircularAgentDrawable()
                if (circularBitmap != null) {
                    setImageDrawable(circularBitmap)
                } else {
                    setImageResource(R.drawable.ic_pill_chat)
                }
            }
            bubbleImageBtn = avatarBtn
            addView(avatarBtn, LinearLayout.LayoutParams(dp(56), dp(56)))

            val resumeBtn = TextView(context).apply {
                text = "استئناف الوكيل"
                setTextColor("#04211D".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                minHeight = dp(48)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor("#14B8A6".toColorInt())
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), Color.argb(70, 255, 255, 255))
                }
                visibility = View.GONE
                setOnClickListener {
                    callbacks.onResumeAgent()
                }
            }
            bubbleResumeBtn = resumeBtn
            addView(
                resumeBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(8)
                }
            )

            // 1.1.3: عند التسليم لا تختفي الحقيقة ولا الإيقاف — شارة
            // «أنت تتحكم» وزر أحمر 48dp ينهي الجلسة فورًا بلا إعادة
            // فتح الحبّة أولًا.
            val controlLabel = TextView(context).apply {
                text = PlaySession.controlChipAr(PlaySession.ControlHolder.USER)
                contentDescription = PlaySession.controlHintAr(PlaySession.ControlHolder.USER)
                setTextColor("#04211D".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                minHeight = dp(48)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor("#F59E0B".toColorInt())
                    cornerRadius = dp(22).toFloat()
                }
                visibility = View.GONE
            }
            bubbleControlLabel = controlLabel
            addView(
                controlLabel,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            )

            val bubbleStop = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#FF3B30".toColorInt(),
                iconRes = R.drawable.ic_pill_stop,
                contentDesc = "إيقاف الجلسة فورًا"
            ) {
                callbacks.onStopImmediately()
            }
            bubbleStop.visibility = View.GONE
            bubbleStopBtn = bubbleStop
            addView(
                bubbleStop,
                LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) }
            )
        }
    }

    private fun buildMiniChatBar(
        widthPx: Int,
        callbacks: FloatingControlCallbacks
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(widthPx, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(184, 20, 20, 24)) // ~72% عتامة داكنة شبه شفافة
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.argb(52, 255, 255, 255))
            }

            // أعلى الشريط: سطح تحكم واحد بالأيقونات الدائرية الثلاثة مصغّرة + طي للحبّة
            val topControlRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(8))
            }

            val titleTv = TextView(context).apply {
                setText(R.string.app_name)
                setTextColor("#AEAEB2".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setOnClickListener {
                    switchModeInternal(FloatingOverlayMode.PILL)
                }
            }
            miniTitleView = titleTv
            topControlRow.addView(
                titleTv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )

            val mPause = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#3A3A3C".toColorInt(),
                iconRes = R.drawable.ic_pill_pause,
                contentDesc = "إيقاف مؤقت"
            ) { callbacks.onTogglePause() }
            miniPauseBtn = mPause

            val mStop = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#FF3B30".toColorInt(),
                iconRes = R.drawable.ic_pill_stop,
                contentDesc = "إيقاف"
            ) { callbacks.onStopImmediately() }
            miniStopBtn = mStop

            val mHand = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#3A3A3C".toColorInt(),
                iconRes = R.drawable.ic_pill_hand,
                contentDesc = "أكمل بنفسي"
            ) { callbacks.onTakeOverByUser() }
            miniHandBtn = mHand

            val mClose = createCircularIconButton(
                sizeDp = 48,
                bgColor = "#48484A".toColorInt(),
                iconRes = R.drawable.ic_pill_close,
                contentDesc = "إغلاق شريط الدردشة"
            ) {
                switchModeInternal(FloatingOverlayMode.PILL)
            }
            miniCloseBtn = mClose

            topControlRow.addView(mPause, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
            topControlRow.addView(mStop, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
            topControlRow.addView(mHand, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
            topControlRow.addView(mClose, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(topControlRow)

            // الصف العلوي: رد الوكيل في فقاعة داكنة صغيرة محاذاة لليمين + زر إعادة المحاولة عند الفشل
            val replyContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.START
            }
            val replyTv = TextView(context).apply {
                text = "أكتب أو تحدّث لأوجّه الوكيل فوراً على هذه الشاشة"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                // v1.0.35 (U-05): 6 lines + tap to expand to the full reply.
                maxLines = 6
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    val expanding = maxLines != Int.MAX_VALUE
                    maxLines = if (expanding) Int.MAX_VALUE else 6
                    // v1.0.35 fix round 2 (F2): أعد حساب التلميح بعد التوسيع/الطي —
                    // يتبدّل بين «اضغط لعرض المزيد» و«اضغط لعرض أقل»، ويختفي للردود القصيرة.
                    updateMiniExpandHint()
                }
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    setColor("#2C2C2E".toColorInt())
                    cornerRadius = dp(14).toFloat()
                }
            }
            miniReplyBubble = replyTv
            replyContainer.addView(
                replyTv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            // v1.0.35 fix round (D6): تلميح اكتشاف صغير — يظهر فقط عندما يتجاوز الرد
            // 6 أسطر فعلاً (يُحدَّث من updateMiniExpandHint بعد كل رد جديد)؛ الضغط عليه
            // يوسّع الرد نفسه. لا يغيّر سلوك الرد ولا شكله عندما يكون قصيراً.
            val expandHintTv = TextView(context).apply {
                text = "اضغط لعرض المزيد"
                setTextColor("#98989F".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                visibility = View.GONE
                setPadding(dp(12), dp(2), dp(12), dp(2))
                setOnClickListener { replyTv.performClick() }
            }
            miniExpandHint = expandHintTv
            replyContainer.addView(
                expandHintTv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val retryTv = TextView(context).apply {
                text = "إعادة المحاولة"
                setTextColor("#04211D".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(12), dp(5), dp(12), dp(5))
                background = GradientDrawable().apply {
                    setColor("#14B8A6".toColorInt())
                    cornerRadius = dp(12).toFloat()
                }
                visibility = View.GONE
            }
            miniRetryBtn = retryTv
            replyContainer.addView(
                retryTv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(6)
                }
            )

            addView(
                replyContainer,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            )

            // الصف السفلي باتجاه RTL: حقل نص مستدير داكن + زر ميكروفون دائري + زر إرسال دائري بتيل #14B8A6
            val inputRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_VERTICAL
            }

            val inputEt = EditText(context).apply {
                hint = "اكتب أمرك للوكيل…"
                setHintTextColor("#AEAEB2".toColorInt())
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 2
                isSingleLine = false
                imeOptions = EditorInfo.IME_ACTION_SEND
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    setColor("#1C1C1E".toColorInt())
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), Color.argb(40, 255, 255, 255))
                }
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_SEND) {
                        val txt = text?.toString()?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            setText("")
                            hideKeyboard(this)
                            callbacks.onMiniChatSubmit(txt)
                        }
                        true
                    } else {
                        false
                    }
                }
            }
            miniInputEditText = inputEt

            val micBtn = createCircularIconButton(
                sizeDp = 38,
                bgColor = "#3A3A3C".toColorInt(),
                iconRes = R.drawable.ic_pill_mic,
                contentDesc = "تحدث بالصوت"
            ) {
                callbacks.onMiniChatMicClick()
            }
            miniMicBtn = micBtn

            val sendBtn = createCircularIconButton(
                sizeDp = 38,
                bgColor = "#14B8A6".toColorInt(),
                iconRes = R.drawable.ic_pill_send,
                contentDesc = "إرسال"
            ) {
                val txt = miniInputEditText?.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    miniInputEditText?.setText("")
                    miniInputEditText?.let { hideKeyboard(it) }
                    callbacks.onMiniChatSubmit(txt)
                }
            }
            miniSendBtn = sendBtn
            sendBtn.setColorFilter("#04211D".toColorInt()) // v1.0.35 (U-14): dark icon on teal (white vector was 2.49:1)

            inputRow.addView(
                inputEt,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
            )
            inputRow.addView(
                micBtn,
                LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                    marginEnd = dp(6)
                }
            )
            inputRow.addView(sendBtn, LinearLayout.LayoutParams(dp(38), dp(38)))
            addView(inputRow)

            // v1.0.31 (N7): مبدّل أوضاع اللعب الفرعية — 3 شرائح
            // (مساعد / مدرب / لاعب) تحت حقل الإدخال؛ الشريحة النشطة
            // ملوّنة، والضغط على النشطة لا يفعل شيئاً. تمرير أفقي
            // إن ضاق العرض (360dp).
            val subModeRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            val chips = PlaySubMode.entries.map { mode ->
                val chip = TextView(context).apply {
                    text = mode.shortBadgeAr
                    setTextColor("#AEAEB2".toColorInt())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(dp(14), dp(6), dp(14), dp(6))
                    background = GradientDrawable().apply {
                        setColor("#2C2C2E".toColorInt())
                        cornerRadius = dp(14).toFloat()
                        setStroke(dp(1), Color.argb(52, 255, 255, 255))
                    }
                    setOnClickListener {
                        if (mode != currentPlaySubMode) {
                            callbacks.onPlaySubModeSelected(mode)
                        }
                    }
                }
                subModeRow.addView(
                    chip,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                )
                mode to chip
            }
            subModeChipViews = chips
            refreshSubModeChips()
            val subModeScroll = android.widget.HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(subModeRow)
            }
            addView(
                subModeScroll,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun buildApprovalPromptCard(
        widthPx: Int,
        callbacks: FloatingControlCallbacks
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(widthPx, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 22, 24, 32))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), "#FFB300".toColorInt())
            }

            val headerTv = TextView(context).apply {
                text = "موافقة مطلوبة قبل التنفيذ"
                setTextColor("#FFD54F".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            addView(headerTv)

            val detailTv = TextView(context).apply {
                text = ""
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, dp(10))
            }
            approvalDetailTextView = detailTv
            addView(detailTv)

            val actionsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_VERTICAL
            }

            val approveBtn = TextView(context).apply {
                text = "موافق، نفّذ"
                gravity = Gravity.CENTER
                setTextColor("#04211D".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                minHeight = dp(48)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor("#14B8A6".toColorInt())
                    cornerRadius = dp(12).toFloat()
                }
                setOnClickListener {
                    callbacks.onApproveSensitiveAction(true)
                }
            }

            val rejectBtn = TextView(context).apply {
                text = "إلغاء"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                minHeight = dp(48)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor("#FF3B30".toColorInt())
                    cornerRadius = dp(12).toFloat()
                }
                setOnClickListener {
                    callbacks.onApproveSensitiveAction(false)
                }
            }

            actionsRow.addView(
                approveBtn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            )
            actionsRow.addView(
                rejectBtn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(actionsRow)
        }
    }

    /**
     * v1.0.31 (N7): يحدّث الوضع الفرعي الحالي ويعيد تلوين شرائح
     * المبدّل إن كان الشريط مبنياً. لا يلمس تفضيل السهم أبداً.
     */
    fun setPlaySubMode(mode: PlaySubMode) {
        currentPlaySubMode = mode
        refreshSubModeChips()
    }

    private fun refreshSubModeChips() {
        subModeChipViews.forEach { (mode, view) ->
            val active = mode == currentPlaySubMode
            view.background = GradientDrawable().apply {
                setColor(
                    if (active) "#0E7C7B".toColorInt() else "#2C2C2E".toColorInt()
                )
                cornerRadius = dp(14).toFloat()
                setStroke(
                    dp(1),
                    if (active) "#2DD4BF".toColorInt() else Color.argb(52, 255, 255, 255)
                )
            }
            view.setTextColor(
                if (active) Color.WHITE else "#AEAEB2".toColorInt()
            )
        }
    }

    fun isMiniChatOpen(): Boolean = currentMode == FloatingOverlayMode.MINI_CHAT

    // v1.0.36 (A-01): وصول اختباري فقط — يقرأ الاختبار منه حالة الطي/التلميح
    // بعد كل رد جديد دون كشف حقول العرض نفسها.
    internal fun miniReplyBubbleForTest(): TextView? = miniReplyBubble
    internal fun miniExpandHintVisibilityForTest(): Int? = miniExpandHint?.visibility

    suspend fun showMiniChat() {
        withContext(Dispatchers.Main) {
            switchModeInternal(FloatingOverlayMode.MINI_CHAT)
        }
    }

    suspend fun updateStatus(statusAr: String, isPaused: Boolean) {
        withContext(Dispatchers.Main) {
            updateStatusInternal(statusAr, isPaused)
        }
    }

    // --- v1.0.29 (arrow): السهم المرئي للتنفيذ ---------------------------
    //
    // يشير السهم إلى العنصر الذي سيعمل عليه الوكيل قبل كل فعل،
    // ويتحرك إليه بتحريك (350ms) لا قفزة، ويبقى ظاهراً طوال
    // التنفيذ مع سطر قصير يبيّن الخطوة الحالية («يضغط تثبيت…»).
    // لا يحجب اللمس أبداً (FLAG_NOT_TOUCHABLE)، ولا يغطّي الهدف
    // (يجلس فوقه ويشير إليه، أو تحته إن كان الهدف قرب الأعلى).
    // غياب إذن التراكب أو غياب الهدف لا يوقف التنفيذ أبداً: يرجع
    // false ويتابع الوكيل عمله بلا سهم.

    /**
     * يحرّك السهم إلى مستطيل الهدف (أو يُبقيه مكانه ويُحدِث نص
     * الخطوة فقط إن كان الهدف null — الهدف ليس على الشاشة بعد).
     * تُستدعى قبل كل فعل من منفّذ الخطة.
     */
    suspend fun pointExecutionArrowAt(target: Rect?, stepAr: String): Boolean {
        if (!Settings.canDrawOverlays(context)) {
            Log.w(TAG, "Cannot show execution arrow: overlay permission not granted.")
            return false
        }
        return withContext(Dispatchers.Main) {
            try {
                val wm = windowManager
                    ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                        ?.also { windowManager = it }
                    ?: return@withContext false

                if (arrowView == null) {
                    val view = buildArrowView()
                    arrowView = view
                    arrowParams = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        overlayLayoutType(),
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                        x = 0
                        y = 0
                    }
                    wm.addView(view, arrowParams)
                    view.measure(
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                    )
                    arrowCurrentX = 0
                    arrowCurrentY = 0
                }

                arrowLabelTextView?.text = context.getString(
                    R.string.overlay_arrow_label, whoControlsLabelAr(), stepAr.ifBlank { "ينفّذ…" }
                )
                val view = arrowView ?: return@withContext false
                if (target != null && !target.isEmpty) {
                    val dm = context.resources.displayMetrics
                    val w = view.measuredWidth.takeIf { it > 0 } ?: dp(120)
                    val h = view.measuredHeight.takeIf { it > 0 } ?: dp(64)
                    val placement = ExecutionArrowGeometry.computePlacement(
                        targetLeft = target.left,
                        targetTop = target.top,
                        targetRight = target.right,
                        targetBottom = target.bottom,
                        screenW = dm.widthPixels,
                        screenH = dm.heightPixels,
                        arrowW = w,
                        arrowH = h,
                        gapPx = dp(8)
                    )
                    setArrowDirection(placement.pointsDown)
                    animateArrowTo(placement.x, placement.y)
                }
                // هدف null: يبقى السهم مكانه ويُحدَّث نص الخطوة فقط.
                arrowVisible = true
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to point execution arrow", e)
                false
            }
        }
    }

    /** يخفي السهم ويزيل نافذته (يُستدعى عند انتهاء التنفيذ). */
    suspend fun hideExecutionArrow() {
        withContext(Dispatchers.Main) {
            hideArrowViewInternal()
        }
    }

    private fun hideArrowViewInternal() {
        arrowAnimator?.cancel()
        arrowAnimator = null
        val view = arrowView
        if (view != null) {
            runCatching { windowManager?.removeView(view) }
        }
        arrowView = null
        arrowLabelTextView = null
        arrowGraphic = null
        arrowParams = null
        arrowVisible = false
    }

    private fun overlayLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    /** يبني نافذة السهم: سطر الخطوة + سهم مرسوم (بلا أيقونة خارجية). */
    private fun buildArrowView(): LinearLayout {
        val label = TextView(context).apply {
            textSize = 13f
            // v1.0.35 (U-04): dark text on the teal label — same value as the
            // Compose token AppleOnTeal (#04211D, 6.8:1 on #14B8A6); white was 2.49:1.
            setTextColor("#04211D".toColorInt())
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor("#14B8A6".toColorInt())
            }
            background = bg
            setPadding(dp(10), dp(6), dp(10), dp(6))
            maxWidth = dp(280)
        }
        arrowLabelTextView = label

        val graphic = ExecutionArrowView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(20))
        }
        arrowGraphic = graphic

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(label)
            addView(graphic)
        }
    }

    /** يقلب اتجاه السهم (فوق الهدف يشير للأسفل، تحته يشير للأعلى). */
    private fun setArrowDirection(pointsDown: Boolean) {
        if (arrowPointsDown == pointsDown && arrowView?.childCount == 2) return
        arrowPointsDown = pointsDown
        val view = arrowView ?: return
        val label = arrowLabelTextView ?: return
        val graphic = arrowGraphic ?: return
        view.removeAllViews()
        if (pointsDown) {
            graphic.rotation = 0f
            view.addView(label)
            view.addView(graphic)
        } else {
            graphic.rotation = 180f
            view.addView(graphic)
            view.addView(label)
        }
    }

    /** يحرّك السهم من موضعه الحالي إلى الهدف خلال 350ms (لا قفزة). */
    private fun animateArrowTo(targetX: Int, targetY: Int) {
        val view = arrowView ?: return
        val params = arrowParams ?: return
        val wm = windowManager ?: return
        if (arrowCurrentX == targetX && arrowCurrentY == targetY) {
            params.x = targetX
            params.y = targetY
            runCatching { wm.updateViewLayout(view, params) }
            return
        }
        arrowAnimator?.cancel()
        val startX = arrowCurrentX
        val startY = arrowCurrentY
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350L
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                arrowCurrentX = (startX + (targetX - startX) * f).toInt()
                arrowCurrentY = (startY + (targetY - startY) * f).toInt()
                params.x = arrowCurrentX
                params.y = arrowCurrentY
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
        arrowAnimator = animator
        animator.start()
    }

    // --- نهاية السهم المرئي ----------------------------------------------

    suspend fun setHostVisible(visible: Boolean) {
        withContext(Dispatchers.Main) {
            isHostVisible = visible
            val root = rootView ?: return@withContext
            if (!visible) {
                if (currentMode == FloatingOverlayMode.MINI_CHAT) {
                    switchModeInternal(FloatingOverlayMode.PILL)
                }
                root.visibility = View.GONE
            } else {
                root.visibility = View.VISIBLE
            }
        }
    }

    suspend fun collapseToHandOverBubble() {
        withContext(Dispatchers.Main) {
            isHandedOverState = true
            agentControls = false
            hideArrowViewInternal()
            isPausedState = true
            switchModeInternal(FloatingOverlayMode.BUBBLE)
            updateButtonIconsForPause(true)
            bubbleResumeBtn?.visibility = View.VISIBLE
            bubbleControlLabel?.visibility = View.VISIBLE
            bubbleStopBtn?.visibility = View.VISIBLE
            refreshControlChip()
            snapParamsToEdge()
        }
    }

    suspend fun resumeFromHandOver() {
        withContext(Dispatchers.Main) {
            isHandedOverState = false
            agentControls = true
            isPausedState = false
            bubbleResumeBtn?.visibility = View.GONE
            switchModeInternal(FloatingOverlayMode.PILL)
            updateStatusInternal("يفكر في الحركة التالية", isPaused = false)
        }
    }

    // v1.0.35 fix round 2 (F2): يُظهر تلميح «اضغط لعرض المزيد» فقط عندما يكون الرد
    // مقصوصاً فعلاً. لا نستخدم lineCount — فهو مقيّد بـ maxLines (6) من محرك
    // StaticLayout نفسه فلا يتجاوز 6 أبداً. الإشارة الصحيحة هي ellipsis السطر
    // الأخير الظاهر (getEllipsisCount)، أو تجاوز عدد الأسطر 6 عند التوسيع.
    // الفحص مزدوج ليصحّ سواء قُرئ التخطيط قبل إعادة التخطيط بعد تغيير maxLines
    // أو بعدها. لا يغيّر سلوك التوسيع.
    private fun updateMiniExpandHint() {
        val bubble = miniReplyBubble ?: return
        val hint = miniExpandHint ?: return
        bubble.post {
            val layout = bubble.layout
            val truncated = layout != null && layout.lineCount > 0 &&
                (layout.lineCount > 6 || layout.getEllipsisCount(layout.lineCount - 1) > 0)
            if (truncated) {
                hint.visibility = View.VISIBLE
                hint.text = if (bubble.maxLines == Int.MAX_VALUE) "اضغط لعرض أقل" else "اضغط لعرض المزيد"
            } else {
                hint.visibility = View.GONE
            }
        }
    }

    suspend fun showMiniChatReply(
        replyOneLine: String,
        onRetry: (() -> Unit)? = null
    ) {
        withContext(Dispatchers.Main) {
            // v1.0.36 (A-01): كل رد جديد يبدأ مطوياً (6 أسطر) — الرد السابق
            // الموسَّع بالضغط لا يبقى موسَّعاً للردود التالية.
            miniReplyBubble?.maxLines = 6
            miniReplyBubble?.text = replyOneLine
            updateMiniExpandHint()
            val retryBtn = miniRetryBtn
            if (retryBtn != null) {
                if (onRetry != null) {
                    retryBtn.visibility = View.VISIBLE
                    retryBtn.setOnClickListener {
                        retryBtn.visibility = View.GONE
                        onRetry()
                    }
                } else {
                    retryBtn.visibility = View.GONE
                    retryBtn.setOnClickListener(null)
                }
            }
        }
    }

    suspend fun setMiniChatVoiceState(isListening: Boolean, partialText: String? = null) {
        withContext(Dispatchers.Main) {
            miniMicBtn?.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor((if (isListening) "#FF3B30" else "#3A3A3C").toColorInt())
            }
            if (!partialText.isNullOrBlank()) {
                miniInputEditText?.setText(partialText)
                miniInputEditText?.setSelection(partialText.length)
            }
            if (isListening) {
                miniReplyBubble?.text = "أستمع إليك الآن…"
                updateMiniExpandHint()
            }
        }
    }

    suspend fun showApprovalPrompt(titleAr: String, detailsAr: String) {
        withContext(Dispatchers.Main) {
            if (rootView == null) return@withContext
            if (previousModeBeforeApproval == null) {
                previousModeBeforeApproval = currentMode
            }
            approvalDetailTextView?.text = buildString {
                append(titleAr.trim())
                if (detailsAr.isNotBlank()) {
                    append("\n")
                    append(detailsAr.trim())
                }
            }
            pillContainer?.visibility = View.GONE
            bubbleRow?.visibility = View.GONE
            miniChatContainer?.visibility = View.GONE
            approvalContainer?.visibility = View.VISIBLE
            isHostVisible = true
            rootView?.visibility = View.VISIBLE
            val params = layoutParams
            val wm = windowManager
            val root = rootView
            if (params != null && wm != null && root != null) {
                miniInputEditText?.let { hideKeyboard(it) }
                params.x = 0
                params.y = getBottomNavClearancePx()
                params.flags = baseNonFocusableFlags()
                runCatching { wm.updateViewLayout(root, params) }
            }
        }
    }

    suspend fun hideApprovalPrompt() {
        withContext(Dispatchers.Main) {
            approvalContainer?.visibility = View.GONE
            val restoreMode = previousModeBeforeApproval
            previousModeBeforeApproval = null
            if (restoreMode != null && rootView != null) {
                switchModeInternal(restoreMode)
            }
        }
    }

    suspend fun dismiss() {
        withContext(Dispatchers.Main) {
            mainHandler.removeCallbacks(dotAnimator)
            val view = rootView ?: return@withContext
            try {
                miniInputEditText?.let { hideKeyboard(it) }
                windowManager?.removeView(view)
            } catch (_: Exception) {
                // تمت إزالة النافذة مسبقاً
            } finally {
                // v1.0.29 (arrow): إزالة نافذة السهم مع بقية التراكب.
                hideArrowViewInternal()
                rootView = null
                pillContainer = null
                bubbleRow = null
                miniChatContainer = null
                statusTextView = null
                pillPauseBtn = null
                pillStopBtn = null
                pillHandBtn = null
                bubbleImageBtn = null
                bubbleResumeBtn = null
                controlChipView = null
                bubbleControlLabel = null
                bubbleStopBtn = null
                miniTitleView = null
                agentControls = true
                miniPauseBtn = null
                miniStopBtn = null
                miniHandBtn = null
                miniCloseBtn = null
                miniReplyBubble = null
                miniExpandHint = null
                miniRetryBtn = null
                miniInputEditText = null
                miniMicBtn = null
                miniSendBtn = null
                approvalContainer = null
                approvalDetailTextView = null
                previousModeBeforeApproval = null
                layoutParams = null
                windowManager = null
                activeCallbacks = null
                isHandedOverState = false
                isPausedState = false
                isHostVisible = true
                currentMode = FloatingOverlayMode.PILL
            }
        }
    }

    private fun updateStatusInternal(statusAr: String, isPaused: Boolean) {
        isPausedState = isPaused
        baseStatusAr = if (isPaused) {
            "متوقف مؤقتاً • اضغط استئناف"
        } else {
            statusAr.ifBlank { "يفكر في الحركة التالية" }
        }
        statusTextView?.text = if (isPaused) baseStatusAr else "$baseStatusAr…"
        updateButtonIconsForPause(isPaused)
        refreshControlChip()
    }

    private fun updateButtonIconsForPause(isPaused: Boolean) {
        val iconRes = if (isPaused) R.drawable.ic_pill_play else R.drawable.ic_pill_pause
        val desc = if (isPaused) "استئناف" else "إيقاف مؤقت"
        val bgHex = if (isPaused) "#0A84FF" else "#3A3A3C"

        pillPauseBtn?.apply {
            setImageResource(iconRes)
            contentDescription = desc
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgHex.toColorInt())
            }
        }
        miniPauseBtn?.apply {
            setImageResource(iconRes)
            contentDescription = desc
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgHex.toColorInt())
            }
        }
    }

    private fun switchModeInternal(target: FloatingOverlayMode) {
        currentMode = target
        approvalContainer?.visibility = View.GONE
        pillContainer?.visibility = if (target == FloatingOverlayMode.PILL) View.VISIBLE else View.GONE
        bubbleRow?.visibility = if (target == FloatingOverlayMode.BUBBLE) View.VISIBLE else View.GONE
        miniChatContainer?.visibility = if (target == FloatingOverlayMode.MINI_CHAT) View.VISIBLE else View.GONE

        val showHandoverControls =
            target == FloatingOverlayMode.BUBBLE && isHandedOverState
        bubbleResumeBtn?.visibility = if (showHandoverControls) View.VISIBLE else View.GONE
        bubbleControlLabel?.visibility = if (showHandoverControls) View.VISIBLE else View.GONE
        bubbleStopBtn?.visibility = if (showHandoverControls) View.VISIBLE else View.GONE
        refreshControlChip()

        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val root = rootView ?: return

        if (target == FloatingOverlayMode.MINI_CHAT) {
            params.x = 0
            params.y = getBottomNavClearancePx()
            params.flags = (WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            runCatching { wm.updateViewLayout(root, params) }
            miniInputEditText?.requestFocus()
        } else {
            miniInputEditText?.let { hideKeyboard(it) }
            params.flags = baseNonFocusableFlags()
            if (target == FloatingOverlayMode.PILL) {
                params.x = 0
                params.y = getBottomNavClearancePx()
            }
            runCatching { wm.updateViewLayout(root, params) }
        }
    }

    private fun snapParamsToEdge() {
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val root = rootView ?: return
        val dm = context.resources.displayMetrics
        val halfScreen = dm.widthPixels / 2
        val targetOffset = (halfScreen - dp(44)).coerceAtLeast(0)
        params.x = if (params.x >= 0) targetOffset else -targetOffset
        params.y = clampYOutsideMiddleBand(params.y, dm.heightPixels)
        runCatching { wm.updateViewLayout(root, params) }
    }

    private fun clampYOutsideMiddleBand(yPx: Int, screenHeightPx: Int): Int {
        val minY = getBottomNavClearancePx()
        val maxY = (screenHeightPx - dp(120)).coerceAtLeast(minY)
        val clamped = yPx.coerceIn(minY, maxY)
        val bottomBandMax = maxOf(minY, (screenHeightPx * 0.24f).toInt())
        val topBandMin = minOf(maxY, (screenHeightPx * 0.72f).toInt())
        return if (clamped in (bottomBandMax + 1) until topBandMin) {
            val distBottom = clamped - bottomBandMax
            val distTop = topBandMin - clamped
            if (distBottom <= distTop) bottomBandMax else topBandMin
        } else {
            clamped
        }
    }

    private fun baseNonFocusableFlags(): Int {
        return WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    }

    private fun createCircularIconButton(
        sizeDp: Int,
        bgColor: Int,
        iconRes: Int,
        contentDesc: String,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            contentDescription = contentDesc
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = dp((sizeDp * 0.25f).toInt().coerceAtLeast(6))
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createCircularAgentDrawable(): BitmapDrawable? {
        return runCatching {
            val src = BitmapFactory.decodeResource(context.resources, R.drawable.ic_agent_glyph_1795550154766)
                ?: return null
            val size = minOf(src.width, src.height)
            val out = createBitmap(size, size)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val r = size / 2f
            canvas.drawCircle(r, r, r, paint)
            out.toDrawable(context.resources)
        }.getOrNull()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTapListener(
        target: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager,
        snapToHorizontalEdge: Boolean,
        onLongPress: (() -> Unit)? = null,
        onTap: () -> Unit
    ) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var moved = false
        var longPressed = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                onLongPress?.invoke()
            }
        }

        target.setOnTouchListener { _, event ->
            val dm = context.resources.displayMetrics
            val maxHorizontalOffset = (dm.widthPixels / 2 - dp(32)).coerceAtLeast(0)
            val maxVerticalOffset = (dm.heightPixels - dp(120)).coerceAtLeast(dp(80))

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    moved = false
                    longPressed = false
                    if (onLongPress != null) {
                        mainHandler.postDelayed(longPressRunnable, 480L)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        params.x = (initialX + dx).coerceIn(-maxHorizontalOffset, maxHorizontalOffset)
                        // مع Gravity.BOTTOM: السحب للأعلى (dy سالب) يزيد المسافة عن الأسفل
                        params.y = (initialY - dy).coerceIn(dp(12), maxVerticalOffset)
                        rootView?.let { runCatching { wm.updateViewLayout(it, params) } }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        onTap()
                    } else if (moved) {
                        params.y = clampYOutsideMiddleBand(params.y, dm.heightPixels)
                        if (snapToHorizontalEdge) {
                            snapParamsToEdge()
                        } else {
                            rootView?.let { runCatching { wm.updateViewLayout(it, params) } }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun hideKeyboard(view: View) {
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun getBottomNavClearancePx(): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val navHeight = if (resId > 0) context.resources.getDimensionPixelSize(resId) else dp(24)
        return navHeight + dp(12)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private class OutsideTouchLinearLayout(context: Context) : LinearLayout(context) {
        var onOutsideTouch: (() -> Unit)? = null

        override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
            if (ev?.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onOutsideTouch?.invoke()
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    /**
     * v1.0.29 (arrow): سهم مرسوم بالكود (ساق + رأس) — بلا أيقونة
     * خارجية. يشير للأسفل افتراضياً؛ يُقلب بـ rotation=180 عند
     * وضعه تحت الهدف.
     */
    private class ExecutionArrowView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#14B8A6".toColorInt()
            style = Paint.Style.FILL
        }
        // مسار مُعاد استعماله: لا تخصيص داخل onDraw (تحذير lint).
        private val arrowPath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val path = arrowPath.apply {
                reset()
                moveTo(w * 0.42f, 0f)
                lineTo(w * 0.58f, 0f)
                lineTo(w * 0.58f, h * 0.55f)
                lineTo(w * 0.85f, h * 0.55f)
                lineTo(w * 0.5f, h)
                lineTo(w * 0.15f, h * 0.55f)
                lineTo(w * 0.42f, h * 0.55f)
                close()
            }
            canvas.drawPath(path, paint)
        }
    }

    /**
     * Slice 1 / play-mode: full-screen transparent canvas drawing a
     * fading ring at each tap and a fading line along each swipe —
     * Ali sees the agent's finger. NOT_TOUCHABLE: never blocks his
     * own touch. Marks self-expire; no state leaks between sessions.
     */
    private class TapTraceView(context: Context) : View(context) {
        private data class Mark(
            val x1: Float, val y1: Float,
            val x2: Float, val y2: Float,
            val isLine: Boolean,
            val startedMs: Long
        )

        private val marks = mutableListOf<Mark>()
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#14B8A6".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#14B8A6".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
        }

        fun flash(x: Float, y: Float) {
            marks.add(Mark(x, y, x, y, false, System.currentTimeMillis()))
            invalidate()
        }

        fun trace(x1: Float, y1: Float, x2: Float, y2: Float) {
            marks.add(Mark(x1, y1, x2, y2, true, System.currentTimeMillis()))
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = System.currentTimeMillis()
            marks.removeAll { now - it.startedMs > 900L }
            for (mark in marks) {
                val age = (now - mark.startedMs).coerceIn(0L, 900L)
                val alpha = (255 * (1f - age / 900f)).toInt().coerceIn(0, 255)
                if (mark.isLine) {
                    linePaint.alpha = alpha
                    canvas.drawLine(mark.x1, mark.y1, mark.x2, mark.y2, linePaint)
                    canvas.drawCircle(mark.x2, mark.y2, 18f, linePaint)
                } else {
                    ringPaint.alpha = alpha
                    val radius = 24f + 44f * (age / 900f)
                    canvas.drawCircle(mark.x1, mark.y1, radius, ringPaint)
                    canvas.drawCircle(mark.x1, mark.y1, 8f, ringPaint)
                }
            }
            if (marks.isNotEmpty()) postInvalidateDelayed(33L)
        }
    }
}
