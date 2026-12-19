package com.graphium.dialer.ui.view

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ArgbEvaluator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.AttrRes
import com.google.android.material.button.MaterialButton
import com.graphium.dialer.R

class CallControlButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val button: MaterialButton
    private val label: TextView
    private var internalListener: ((Boolean) -> Unit)? = null
    private var recordingAnimator: AnimatorSet? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        
        isClickable = true
        isFocusable = true
        
        val outValue = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
        setBackgroundResource(outValue.resourceId)

        LayoutInflater.from(context).inflate(R.layout.view_call_control_button, this, true)

        button = findViewById(R.id.control_button)
        label = findViewById(R.id.control_label)

        button.isClickable = false
        button.isFocusable = false
        label.isClickable = false
        label.isFocusable = false

        context.theme.obtainStyledAttributes(attrs, R.styleable.CallControlButton, 0, 0).apply {
            try {
                val btnText = getString(R.styleable.CallControlButton_android_text)
                val btnSrc = getResourceId(R.styleable.CallControlButton_android_src, 0)
                val isCheckable = getBoolean(R.styleable.CallControlButton_android_checkable, false)

                label.text = btnText
                if (btnSrc != 0) {
                    button.setIconResource(btnSrc)
                }
                button.isCheckable = isCheckable
            } finally {
                recycle()
            }
        }

        button.addOnCheckedChangeListener { _, isChecked ->
            updateVisualState(isChecked)
            internalListener?.invoke(isChecked)
        }
        
        updateVisualState(button.isChecked)
    }

    private fun updateVisualState(isChecked: Boolean) {
        val radiusDp = if (isChecked && button.isCheckable) 16f else 28f
        val radiusPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            radiusDp,
            resources.displayMetrics
        )
        
        button.shapeAppearanceModel = button.shapeAppearanceModel.toBuilder()
            .setAllCornerSizes(radiusPx)
            .build()

        if (!button.isCheckable) {
            button.backgroundTintList = ColorStateList.valueOf(getThemeColor(com.google.android.material.R.attr.colorPrimaryContainer))
            button.iconTint = ColorStateList.valueOf(getThemeColor(com.google.android.material.R.attr.colorOnPrimaryContainer))
            return
        }

        if (isChecked) {
            button.backgroundTintList = ColorStateList.valueOf(getThemeColor(androidx.appcompat.R.attr.colorPrimary))
            button.iconTint = ColorStateList.valueOf(getThemeColor(com.google.android.material.R.attr.colorOnPrimary))
        } else {
            button.backgroundTintList = ColorStateList.valueOf(getThemeColor(com.google.android.material.R.attr.colorPrimaryContainer))
            button.iconTint = ColorStateList.valueOf(getThemeColor(com.google.android.material.R.attr.colorOnPrimaryContainer))
        }
    }

    private fun getThemeColor(@AttrRes attr: Int): Int {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    fun setIconResource(resId: Int) {
        button.setIconResource(resId)
    }

    fun setText(text: String) {
        label.text = text
    }

    override fun performClick(): Boolean {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (button.isCheckable) {
            button.isChecked = !button.isChecked
        } else {
            // If not checkable, trigger the ripple manually for feedback
            button.isPressed = true
            postDelayed({ button.isPressed = false }, 100)
        }
        return super.performClick()
    }

    fun setOnCheckedChangeListener(listener: (Boolean) -> Unit) {
        this.internalListener = listener
    }

    fun isChecked(): Boolean = button.isChecked
    
    fun setChecked(checked: Boolean) {
        button.isChecked = checked
    }

    fun setCheckedSilently(checked: Boolean) {
        val oldListener = internalListener
        internalListener = null

        button.isChecked = checked
        updateVisualState(checked)

        internalListener = oldListener
    }

    fun setRecording(isRecording: Boolean) {
        recordingAnimator?.cancel()
        if (isRecording) {
            val alphaAnim = ValueAnimator.ofFloat(1f, 0.4f).apply {
                duration = 400
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { 
                    this@CallControlButton.alpha = it.animatedValue as Float
                }
                addListener(object : Animator.AnimatorListener {
                    override fun onAnimationStart(animation: Animator) {
                        applyRandomColor()
                    }
                    override fun onAnimationEnd(animation: Animator) {}
                    override fun onAnimationCancel(animation: Animator) {}
                    override fun onAnimationRepeat(animation: Animator) {
                        // Change color every time the pulse reverses direction
                        applyRandomColor()
                    }
                })
            }

            recordingAnimator = AnimatorSet().apply {
                play(alphaAnim)
                start()
            }
        } else {
            recordingAnimator = null
            alpha = 1f
            updateVisualState(button.isChecked)
        }
    }

    private fun applyRandomColor() {
        val randomColor = Color.rgb((0..255).random(), (0..255).random(), (0..255).random())
        button.backgroundTintList = ColorStateList.valueOf(randomColor)
        val iconColor = if (isColorDark(randomColor)) Color.WHITE else Color.BLACK
        button.iconTint = ColorStateList.valueOf(iconColor)
    }

    private fun isColorDark(color: Int): Boolean {
        val darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255
        return darkness >= 0.5
    }
}
