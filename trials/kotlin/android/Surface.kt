package local.mythen.trial.kotlinapp

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal object Ink {
    val background = Color.rgb(16, 21, 29)
    val surface = Color.rgb(25, 35, 50)
    val primary = Color.rgb(241, 245, 250)
    val secondary = Color.rgb(186, 200, 216)
    val teal = Color.rgb(131, 228, 236)
    val amber = Color.rgb(255, 202, 130)
    val red = Color.rgb(255, 179, 193)
    val muted = Color.rgb(37, 53, 71)
}

/** Views for one rendering only. A removed control cannot dispatch into its successor. */
internal class Surface(val activity: Activity, val current: () -> Boolean) {
    fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()
    fun shape(color: Int, radius: Int = 12) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(28))
    }
    val scroll = ScrollView(activity).apply {
        setBackgroundColor(Ink.background)
        isFillViewport = true
        addView(content, MATCH_PARENT, WRAP_CONTENT)
    }

    private fun LinearLayout.attach(child: View, gap: Int, weight: Float = 1f) {
        val row = orientation == LinearLayout.HORIZONTAL
        val params = if (row) LinearLayout.LayoutParams(0, WRAP_CONTENT, weight)
        else LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        if (row && childCount > 0) params.marginStart = dp(6)
        params.topMargin = dp(gap)
        addView(child, params)
    }

    fun LinearLayout.group(row: Boolean = false, card: Boolean = false, gap: Int = 8): LinearLayout {
        val group = LinearLayout(activity).apply {
            orientation = if (row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            if (card) {
                background = shape(Ink.surface)
                setPadding(dp(14), dp(10), dp(14), dp(14))
            }
        }
        attach(group, gap)
        return group
    }

    fun LinearLayout.label(
        message: String,
        color: Int = Ink.primary,
        size: Int = 16,
        bold: Boolean = false,
        mono: Boolean = false,
        gap: Int = 4,
        weight: Float = 1f
    ): TextView {
        val label = TextView(activity).apply {
            text = message
            setTextColor(color)
            textSize = size.toFloat()
            typeface = if (mono) Typeface.MONOSPACE else Typeface.DEFAULT
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        attach(label, gap, weight)
        return label
    }

    fun LinearLayout.action(
        caption: String,
        filled: Boolean = false,
        ink: Int = Ink.teal,
        weight: Float = 1f,
        run: () -> Unit
    ): Button {
        val button = Button(activity).apply {
            isAllCaps = false
            text = caption
            textSize = 15f
            setTextColor(if (filled) Ink.background else ink)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0f
            minWidth = 0
            minHeight = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            val fill = shape(if (filled) ink else Ink.muted, 10)
            background = RippleDrawable(ColorStateList.valueOf(0x4483E4EC), fill, null)
            setOnFocusChangeListener { _, focused ->
                fill.setStroke(if (focused) dp(2) else 0, if (filled) Ink.background else ink)
            }
            setOnClickListener { if (current()) run() }
        }
        attach(button, 6, weight)
        return button
    }
}
