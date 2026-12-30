package com.glintschedule.app.control

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Pure-native TYPE_ACCESSIBILITY_OVERLAY visual feedback layer for AI screen control:
 * - Soft luminous breathing edge aura (non-touchable, never blocks gestures)
 * - Dual-ring tap ripple at exact click coordinates
 * - Glowing swipe trail & moving orb along gesture paths
 * - Compact top status pill with one-tap red emergency stop button
 *
 * Automatically removes all overlay windows after 1.8s of inactivity -> zero idle battery drain.
 * Requires zero extra overlay permission because it runs inside AccessibilityService.
 */
class ScreenControlOverlay(
    private val context: Context,
    private val onEmergencyStop: () -> Unit
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var fxView: AuraEffectsView? = null
    private var pillView: LinearLayout? = null
    private var pillLabel: TextView? = null

    private val autoDismissRunnable = Runnable { dismissAll() }

    fun showStatus(label: String) {
        mainHandler.post {
            ensureOverlaysAttached()
            pillLabel?.text = "✦ $label"
            fxView?.visibility = View.VISIBLE
            pillView?.visibility = View.VISIBLE
            fxView?.startBreathing()
            rescheduleAutoDismiss()
        }
    }

    fun showTapRipple(x: Float, y: Float, label: String) {
        mainHandler.post {
            ensureOverlaysAttached()
            pillLabel?.text = "✦ $label"
            fxView?.visibility = View.VISIBLE
            pillView?.visibility = View.VISIBLE
            fxView?.startBreathing()
            fxView?.triggerRipple(x, y)
            rescheduleAutoDismiss()
        }
    }

    fun showSwipeTrail(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long, label: String) {
        mainHandler.post {
            ensureOverlaysAttached()
            pillLabel?.text = "✦ $label"
            fxView?.visibility = View.VISIBLE
            pillView?.visibility = View.VISIBLE
            fxView?.startBreathing()
            fxView?.triggerSwipe(x1, y1, x2, y2, durationMs)
            rescheduleAutoDismiss()
        }
    }

    /** Temporarily hides overlays during takeScreenshot so the glow doesn't pollute vision input. */
    fun setTemporarilyHidden(hidden: Boolean) {
        mainHandler.post {
            val vis = if (hidden) View.GONE else View.VISIBLE
            fxView?.visibility = vis
            pillView?.visibility = vis
        }
    }

    fun dismissAll() {
        mainHandler.removeCallbacks(autoDismissRunnable)
        val run = Runnable {
            fxView?.stopAllAnimations()
            fxView?.let { v -> runCatching { wm.removeViewImmediate(v) } }
            pillView?.let { v -> runCatching { wm.removeViewImmediate(v) } }
            fxView = null
            pillView = null
            pillLabel = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else mainHandler.post(run)
    }

    private fun rescheduleAutoDismiss() {
        mainHandler.removeCallbacks(autoDismissRunnable)
        mainHandler.postDelayed(autoDismissRunnable, 1_800L)
    }

    @SuppressLint("SetTextI18n")
    private fun ensureOverlaysAttached() {
        if (fxView == null) {
            val view = AuraEffectsView(context)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            if (runCatching { wm.addView(view, lp) }.isSuccess) {
                fxView = view
            }
        }

        if (pillView == null) {
            val density = context.resources.displayMetrics.density
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val padH = (12 * density).toInt()
                val padV = (7 * density).toInt()
                setPadding(padH, padV, padH, padV)
                background = GradientDrawable().apply {
                    cornerRadius = 24f * density
                    setColor(Color.parseColor("#D9111827"))
                    setStroke((1 * density).toInt(), Color.parseColor("#5560A5FA"))
                }
            }

            val label = TextView(context).apply {
                text = "✦ AI 操控中"
                textSize = 12f
                setTextColor(Color.WHITE)
                maxLines = 1
            }

            val stopBtn = TextView(context).apply {
                text = "急停"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                val spH = (9 * density).toInt()
                val spV = (3 * density).toInt()
                setPadding(spH, spV, spH, spV)
                background = GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(Color.parseColor("#E11D48"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = (10 * density).toInt() }
                setOnClickListener {
                    dismissAll()
                    onEmergencyStop()
                }
            }

            container.addView(label)
            container.addView(stopBtn)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = (52 * density).toInt()
            }

            if (runCatching { wm.addView(container, lp) }.isSuccess) {
                pillView = container
                pillLabel = label
            }
        }
    }

    private class AuraEffectsView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density

        private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val borderRect = RectF()

        private var breathPhase = 0f
        private var breathAnimator: ValueAnimator? = null

        private var rippleX = 0f
        private var rippleY = 0f
        private var rippleProgress = -1f
        private var rippleAnimator: ValueAnimator? = null

        private var swipeX1 = 0f
        private var swipeY1 = 0f
        private var swipeX2 = 0f
        private var swipeY2 = 0f
        private var swipeProgress = -1f
        private var swipeAnimator: ValueAnimator? = null

        fun startBreathing() {
            if (breathAnimator?.isRunning == true) return
            breathAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1600L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    breathPhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun triggerRipple(x: Float, y: Float) {
            rippleAnimator?.cancel()
            rippleX = x
            rippleY = y
            rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 520L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    rippleProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun triggerSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
            swipeAnimator?.cancel()
            swipeX1 = x1
            swipeY1 = y1
            swipeX2 = x2
            swipeY2 = y2
            swipeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (durationMs + 220L).coerceIn(360L, 1400L)
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    swipeProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopAllAnimations() {
            breathAnimator?.cancel()
            rippleAnimator?.cancel()
            swipeAnimator?.cancel()
            breathAnimator = null
            rippleAnimator = null
            swipeAnimator = null
            rippleProgress = -1f
            swipeProgress = -1f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            // 1. Soft breathing luminous edge aura
            val glowW = (5f + breathPhase * 5f) * density
            val alpha = (95 + breathPhase * 80).toInt().coerceIn(0, 255)
            auraPaint.strokeWidth = glowW
            auraPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.argb(alpha, 56, 189, 248),
                    Color.argb(alpha, 129, 140, 248),
                    Color.argb(alpha, 192, 132, 252),
                    Color.argb(alpha, 59, 130, 246)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            val inset = glowW / 2f
            borderRect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(borderRect, 28f * density, 28f * density, auraPaint)

            // 2. Dual-ring tap ripple
            if (rippleProgress in 0f..1f) {
                val inv = 1f - rippleProgress
                val r1 = (10f + rippleProgress * 44f) * density
                val r2 = (6f + rippleProgress * 26f) * density

                ripplePaint.color = Color.argb((220 * inv).toInt(), 59, 130, 246)
                ripplePaint.strokeWidth = (3f * inv + 1f) * density
                canvas.drawCircle(rippleX, rippleY, r1, ripplePaint)

                ripplePaint.color = Color.argb((235 * inv).toInt(), 192, 132, 252)
                ripplePaint.strokeWidth = 2f * density
                canvas.drawCircle(rippleX, rippleY, r2, ripplePaint)

                dotPaint.color = Color.argb((240 * inv).toInt(), 255, 255, 255)
                canvas.drawCircle(rippleX, rippleY, (7f * inv + 2f) * density, dotPaint)
            }

            // 3. Swipe trail & moving orb
            if (swipeProgress in 0f..1f) {
                val inv = 1f - swipeProgress * 0.65f
                val headX = swipeX1 + (swipeX2 - swipeX1) * swipeProgress
                val headY = swipeY1 + (swipeY2 - swipeY1) * swipeProgress

                trailPaint.strokeWidth = 6f * density
                trailPaint.shader = LinearGradient(
                    swipeX1, swipeY1, headX, headY,
                    Color.argb((30 * inv).toInt(), 96, 165, 250),
                    Color.argb((225 * inv).toInt(), 168, 85, 247),
                    Shader.TileMode.CLAMP
                )
                canvas.drawLine(swipeX1, swipeY1, headX, headY, trailPaint)

                dotPaint.color = Color.argb((230 * inv).toInt(), 255, 255, 255)
                canvas.drawCircle(headX, headY, 8f * density, dotPaint)
            }
        }
    }
}
