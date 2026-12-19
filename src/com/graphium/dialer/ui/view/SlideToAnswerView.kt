package com.graphium.dialer.ui.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import com.graphium.dialer.R

/**
 * The incoming call slider: a handle in the middle of a pill, slide it right to answer or left to
 * decline. It springs back unless pulled past [TRIGGER] of the way to an end. Both actions are
 * also exposed as accessibility actions, since a drag can't be done with a screen reader.
 */
class SlideToAnswerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var onAnswer: (() -> Unit)? = null
    var onDecline: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val track = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
        color = 0xFFFFFFFF.toInt()
    }
    private val answerIcon = ContextCompat.getDrawable(context, R.drawable.call_answer)!!.mutate()
    private val declineIcon = ContextCompat.getDrawable(context, R.drawable.ic_call_end)!!.mutate()

    private var offset = 0f
    private var downX = 0f
    private var startOffset = 0f
    private var dragging = false
    private var fired = false
    private var pastTrigger = false

    private val thumbRadius get() = height / 2f - 6 * density
    private val maxOffset get() = width / 2f - height / 2f

    init {
        isClickable = true
        isFocusable = true
        ViewCompat.addAccessibilityAction(this, context.getString(R.string.slide_answer)) { _, _ ->
            trigger(answer = true); true
        }
        ViewCompat.addAccessibilityAction(this, context.getString(R.string.slide_decline)) { _, _ ->
            trigger(answer = false); true
        }
        contentDescription = context.getString(R.string.slide_description)
    }

    /** Back to the middle, ready for the next call. */
    fun reset() {
        fired = false
        offset = 0f
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize((80 * density).toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val progress = if (maxOffset > 0) (offset / maxOffset).coerceIn(-1f, 1f) else 0f

        // Track: dark, tinted red or green as the handle moves.
        val neutral = 0xFF3A3A3C.toInt()
        paint.color = when {
            progress < 0 -> ColorUtils.blendARGB(neutral, RED, -progress * 0.6f)
            progress > 0 -> ColorUtils.blendARGB(neutral, GREEN, progress * 0.6f)
            else -> neutral
        }
        track.set(0f, 0f, w, h)
        canvas.drawRoundRect(track, h / 2, h / 2, paint)

        // Labels at the ends, fading under the handle.
        val base = h / 2 - (textPaint.descent() + textPaint.ascent()) / 2
        textPaint.alpha = (255 * (1 - Math.abs(progress) * 0.7f)).toInt()
        canvas.drawText("‹  " + context.getString(R.string.slide_decline), w * 0.24f, base, textPaint)
        canvas.drawText(context.getString(R.string.slide_answer) + "  ›", w * 0.76f, base, textPaint)

        // Handle: neutral white; red with the hang-up icon to the left, green with the phone to the right.
        val cx = w / 2 + offset
        val cy = h / 2
        paint.color = when {
            progress < -0.02f -> ColorUtils.blendARGB(0xFFFFFFFF.toInt(), RED, -progress)
            progress > 0.02f -> ColorUtils.blendARGB(0xFFFFFFFF.toInt(), GREEN, progress)
            else -> 0xFFFFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, thumbRadius, paint)

        val icon = if (progress < -0.02f) declineIcon else answerIcon
        val tint = if (Math.abs(progress) > 0.5f) 0xFFFFFFFF.toInt()
            else if (progress < -0.02f) RED else GREEN
        DrawableCompat.setTint(icon, tint)
        val half = (14 * density).toInt()
        icon.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        icon.draw(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (fired || Math.abs(event.x - (width / 2f + offset)) > thumbRadius * 1.6f) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                downX = event.x
                startOffset = offset
                pastTrigger = false
                return true
            }
            MotionEvent.ACTION_MOVE -> if (dragging && !fired) {
                offset = (startOffset + event.x - downX).coerceIn(-maxOffset, maxOffset)
                val past = Math.abs(offset) >= maxOffset * TRIGGER
                if (past && !pastTrigger) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                pastTrigger = past
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    Math.abs(offset) >= maxOffset * TRIGGER) {
                    trigger(answer = offset > 0)
                } else {
                    ValueAnimator.ofFloat(offset, 0f).apply {
                        duration = 180
                        interpolator = DecelerateInterpolator()
                        addUpdateListener { offset = it.animatedValue as Float; invalidate() }
                        start()
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun trigger(answer: Boolean) {
        if (fired) return
        fired = true
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        offset = if (answer) maxOffset else -maxOffset
        invalidate()
        if (answer) onAnswer?.invoke() else onDecline?.invoke()
    }

    private companion object {
        /** How far toward an end (0..1 of the travel) the handle must be pulled to trigger. */
        const val TRIGGER = 0.7f
        const val GREEN = 0xFF2E7D32.toInt()
        const val RED = 0xFFD32F2F.toInt()
    }
}
