package com.cinemasub.livetranslate.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.cinemasub.livetranslate.R
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.SessionStatus
import com.cinemasub.livetranslate.model.SubtitleDisplay
import kotlin.math.abs
import kotlin.math.roundToInt

class OverlayManager(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onToggleSubtitleVisible: () -> Unit,
    private val onToggleTouchLock: () -> Unit,
    private val onOpenApp: () -> Unit,
    private val onStopSession: () -> Unit,
    private val onVerticalPositionChanged: (Float) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val arabicBold: Typeface? = ResourcesCompat.getFont(context, R.font.tajawal_bold)
    private val arabicMedium: Typeface? = ResourcesCompat.getFont(context, R.font.tajawal_medium)
    private val arabicRegular: Typeface? = ResourcesCompat.getFont(context, R.font.tajawal_regular)

    private var subtitleContainer: LinearLayout? = null
    private var subtitleParams: WindowManager.LayoutParams? = null
    private var arabicTextView: TextView? = null
    private var originalTextView: TextView? = null
    private var statusBadgeView: TextView? = null
    private var subtitleBox: LinearLayout? = null

    private var bubbleContainer: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var expandedPanel: LinearLayout? = null
    private var pauseBtn: ImageButton? = null
    private var visibilityBtn: ImageButton? = null
    private var lockBtn: ImageButton? = null

    private var isShown = false
    private var isPreviewOnly = false
    private var bubbleExpanded = false

    private var currentSettings = AppSettings()
    private var currentSubtitle = SubtitleDisplay()
    private var currentStatus: SessionStatus = SessionStatus.Idle
    private var currentSubtitleVisible = true

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun show(settings: AppSettings, previewOnly: Boolean = false) {
        mainHandler.post {
            if (!canDrawOverlays()) return@post
            currentSettings = settings
            isPreviewOnly = previewOnly

            if (!isShown) {
                attachSubtitleWindow()
                if (!previewOnly && settings.showQuickBubble) {
                    attachQuickBubbleWindow()
                }
                isShown = true
            } else {
                // Manage bubble presence dynamically
                if (!previewOnly && settings.showQuickBubble && bubbleContainer == null) {
                    attachQuickBubbleWindow()
                } else if ((previewOnly || !settings.showQuickBubble) && bubbleContainer != null) {
                    detachQuickBubbleWindow()
                }
            }
            renderAll()
        }
    }

    fun updateSettings(settings: AppSettings) {
        mainHandler.post {
            currentSettings = settings
            if (!isShown) return@post

            // Update bubble presence
            if (!isPreviewOnly) {
                if (settings.showQuickBubble && bubbleContainer == null) {
                    attachQuickBubbleWindow()
                } else if (!settings.showQuickBubble && bubbleContainer != null) {
                    detachQuickBubbleWindow()
                }
            }
            applySubtitleWindowFlags()
            renderAll()
        }
    }

    fun updateSubtitle(display: SubtitleDisplay) {
        mainHandler.post {
            currentSubtitle = display
            if (isShown) renderSubtitle()
        }
    }

    fun updateStatus(status: SessionStatus) {
        mainHandler.post {
            currentStatus = status
            if (isShown) renderAll()
        }
    }

    fun updateSubtitleVisible(visible: Boolean) {
        mainHandler.post {
            currentSubtitleVisible = visible
            if (isShown) renderAll()
        }
    }

    fun hide() {
        mainHandler.post {
            detachSubtitleWindow()
            detachQuickBubbleWindow()
            isShown = false
            isPreviewOnly = false
            bubbleExpanded = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSubtitleWindow() {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(9), dp(16), dp(10))
        }

        val badge = TextView(context).apply {
            typeface = arabicMedium
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(Color.parseColor("#E5A93C"))
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(8), dp(2), dp(8), dp(3))
        }

        val origView = TextView(context).apply {
            typeface = arabicRegular
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#D4DCE8"))
            gravity = Gravity.CENTER
            maxLines = 1
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(2))
        }

        val arView = TextView(context).apply {
            typeface = arabicBold
            gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(2).toFloat(), 1.08f)
        }

        box.addView(badge)
        box.addView(origView)
        box.addView(arView)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), 0, dp(14), 0)
            addView(
                box,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val screenHeight = context.resources.displayMetrics.heightPixels
        val yOffset = (screenHeight * currentSettings.verticalPositionFraction).roundToInt()

        val flags = buildSubtitleFlags()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = yOffset
        }

        var initialY = 0
        var initialTouchY = 0f
        var dragging = false

        box.setOnTouchListener { _, event ->
            if (currentSettings.touchThroughLocked && !isPreviewOnly) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = (initialTouchY - event.rawY).roundToInt()
                    if (abs(delta) > dp(4)) dragging = true
                    val maxOffset = (context.resources.displayMetrics.heightPixels * 0.85f).roundToInt()
                    val minOffset = (context.resources.displayMetrics.heightPixels * 0.03f).roundToInt()
                    params.y = (initialY + delta).coerceIn(minOffset, maxOffset)
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val height = context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
                        val fraction = (params.y.toFloat() / height.toFloat()).coerceIn(0.03f, 0.85f)
                        onVerticalPositionChanged(fraction)
                    }
                    true
                }
                else -> false
            }
        }

        subtitleContainer = root
        subtitleParams = params
        subtitleBox = box
        statusBadgeView = badge
        originalTextView = origView
        arabicTextView = arView

        runCatching { windowManager.addView(root, params) }
    }

    private fun buildSubtitleFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (currentSettings.touchThroughLocked && !isPreviewOnly) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun applySubtitleWindowFlags() {
        val root = subtitleContainer ?: return
        val params = subtitleParams ?: return
        params.flags = buildSubtitleFlags()
        val screenHeight = context.resources.displayMetrics.heightPixels
        params.y = (screenHeight * currentSettings.verticalPositionFraction).roundToInt()
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachQuickBubbleWindow() {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#CC0D131F"))
                setStroke(dp(1), Color.parseColor("#66E5A93C"))
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        // Main toggle chip
        val mainChip = TextView(context).apply {
            text = "CC"
            typeface = arabicBold
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#E5A93C"))
            gravity = Gravity.CENTER
            minWidth = dp(34)
            minHeight = dp(34)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }

        val btnPause = createBubbleIconBtn(android.R.drawable.ic_media_pause) {
            onTogglePause()
        }
        val btnVis = createBubbleIconBtn(android.R.drawable.ic_menu_view) {
            onToggleSubtitleVisible()
        }
        val btnLock = createBubbleIconBtn(android.R.drawable.ic_lock_idle_lock) {
            onToggleTouchLock()
        }
        val btnOpen = createBubbleIconBtn(android.R.drawable.ic_menu_manage) {
            bubbleExpanded = false
            renderBubble()
            onOpenApp()
        }
        val btnClose = createBubbleIconBtn(android.R.drawable.ic_menu_close_clear_cancel, tintHex = "#FF6B6B") {
            onStopSession()
        }

        panel.addView(btnPause)
        panel.addView(btnVis)
        panel.addView(btnLock)
        panel.addView(btnOpen)
        panel.addView(btnClose)

        root.addView(mainChip)
        root.addView(panel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(160)
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        mainChip.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).roundToInt() // gravity END
                    val dy = (event.rawY - touchY).roundToInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    params.x = (initialX + dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(dp(40))
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        bubbleExpanded = !bubbleExpanded
                        renderBubble()
                    }
                    true
                }
                else -> false
            }
        }

        bubbleContainer = root
        bubbleParams = params
        expandedPanel = panel
        pauseBtn = btnPause
        visibilityBtn = btnVis
        lockBtn = btnLock

        runCatching { windowManager.addView(root, params) }
    }

    private fun createBubbleIconBtn(
        iconRes: Int,
        tintHex: String = "#E6ECF5",
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1FFFFFFF"))
            }
            imageTintList = ColorStateList.valueOf(Color.parseColor(tintHex))
            setPadding(dp(7), dp(7), dp(7), dp(7))
            val lp = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(4)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun renderAll() {
        renderSubtitle()
        renderBubble()
    }

    private fun renderSubtitle() {
        val box = subtitleBox ?: return
        val arView = arabicTextView ?: return
        val origView = originalTextView ?: return
        val badge = statusBadgeView ?: return
        val root = subtitleContainer ?: return

        if (!currentSubtitleVisible && !isPreviewOnly) {
            root.visibility = View.GONE
            return
        }

        val s = currentSettings
        val alphaInt = (s.backgroundOpacity.coerceIn(0f, 0.95f) * 255).roundToInt()
        val bgColor = Color.argb(alphaInt, 8, 11, 16)
        box.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(bgColor)
        }

        arView.setTextSize(TypedValue.COMPLEX_UNIT_SP, s.fontSizeSp)
        arView.setTextColor(s.subtitleColorArgb.toInt())
        arView.maxLines = s.maxLines
        if (s.textShadowEnabled) {
            arView.setShadowLayer(6f, 0f, 2f, Color.argb(230, 0, 0, 0))
            origView.setShadowLayer(4f, 0f, 1.5f, Color.argb(210, 0, 0, 0))
        } else {
            arView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            origView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        }

        if (isPreviewOnly) {
            root.visibility = View.VISIBLE
            badge.visibility = View.VISIBLE
            badge.setTextColor(Color.parseColor("#E5A93C"))
            badge.text = "معاينة حية • اسحب لتغيير الموقع"
            origView.visibility = if (s.showOriginalText) View.VISIBLE else View.GONE
            origView.text = "We don't have much time, follow me!"
            arView.text = if (s.maxLines <= 1) {
                "ليس لدينا وقت كثير، اتبعني الآن!"
            } else {
                "ليس لدينا الكثير من الوقت،\nاتبعني فوراً قبل أن يغلق الباب!"
            }
            return
        }

        val hasSubtitle = currentSubtitle.arabicText.isNotBlank()
        when (val st = currentStatus) {
            is SessionStatus.SilentOrBlocked -> {
                root.visibility = View.VISIBLE
                badge.visibility = View.VISIBLE
                badge.setTextColor(Color.parseColor("#FF9E64"))
                badge.text = "صمت أو تطبيق محمي يمنع التقاط الصوت (مثل Netflix)"
                if (hasSubtitle) {
                    arView.visibility = View.VISIBLE
                    arView.text = currentSubtitle.arabicText
                } else {
                    arView.visibility = View.GONE
                }
                origView.visibility = View.GONE
            }
            is SessionStatus.Error -> {
                root.visibility = View.VISIBLE
                badge.visibility = View.VISIBLE
                badge.setTextColor(Color.parseColor("#FF6B6B"))
                badge.text = st.message
                origView.visibility = View.GONE
                arView.visibility = View.GONE
            }
            is SessionStatus.Paused -> {
                if (hasSubtitle) {
                    root.visibility = View.VISIBLE
                    badge.visibility = View.VISIBLE
                    badge.setTextColor(Color.parseColor("#E5A93C"))
                    badge.text = "متوقف مؤقتاً"
                    origView.visibility = if (s.showOriginalText && currentSubtitle.originalText.isNotBlank()) View.VISIBLE else View.GONE
                    origView.text = currentSubtitle.originalText
                    arView.visibility = View.VISIBLE
                    arView.text = currentSubtitle.arabicText
                } else {
                    root.visibility = View.GONE
                }
            }
            is SessionStatus.Listening -> {
                if (hasSubtitle) {
                    root.visibility = View.VISIBLE
                    arView.visibility = View.VISIBLE
                    arView.text = currentSubtitle.arabicText
                    origView.visibility = if (s.showOriginalText && currentSubtitle.originalText.isNotBlank()) View.VISIBLE else View.GONE
                    origView.text = currentSubtitle.originalText
                    badge.visibility = if (currentSubtitle.usedSmartAi) View.VISIBLE else View.GONE
                    badge.setTextColor(Color.parseColor("#38BDF8"))
                    badge.text = "AI • ${currentSubtitle.detectedLanguageCode.uppercase()} ← AR"
                } else {
                    root.visibility = View.GONE
                }
            }
            is SessionStatus.Starting -> {
                root.visibility = View.VISIBLE
                badge.visibility = View.VISIBLE
                badge.setTextColor(Color.parseColor("#38BDF8"))
                badge.text = st.message
                origView.visibility = View.GONE
                arView.visibility = View.GONE
            }
            is SessionStatus.Idle -> {
                root.visibility = View.GONE
            }
        }
    }

    private fun renderBubble() {
        expandedPanel?.visibility = if (bubbleExpanded) View.VISIBLE else View.GONE
        val isPaused = currentStatus is SessionStatus.Paused
        pauseBtn?.setImageResource(
            if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
        visibilityBtn?.imageTintList = ColorStateList.valueOf(
            Color.parseColor(if (currentSubtitleVisible) "#38BDF8" else "#6E7B90")
        )
        lockBtn?.imageTintList = ColorStateList.valueOf(
            Color.parseColor(if (currentSettings.touchThroughLocked) "#E5A93C" else "#E6ECF5")
        )
    }

    private fun detachSubtitleWindow() {
        subtitleContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        subtitleContainer = null
        subtitleParams = null
        subtitleBox = null
        arabicTextView = null
        originalTextView = null
        statusBadgeView = null
    }

    private fun detachQuickBubbleWindow() {
        bubbleContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleContainer = null
        bubbleParams = null
        expandedPanel = null
        pauseBtn = null
        visibilityBtn = null
        lockBtn = null
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).roundToInt()
}
