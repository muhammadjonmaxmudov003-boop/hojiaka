package uz.hojiaka.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    const val BLUE = 0xFF1C4F9C.toInt()
    const val TEAL = 0xFF14A0A0.toInt()
    const val INK = 0xFF14213A.toInt()
    const val MUTE = 0xFF5B6B85.toInt()
    const val BG = 0xFFF4F7FB.toInt()
    const val RED = 0xFFD63C34.toInt()

    fun dp(c: Context, v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    fun round(color: Int, radius: Int, c: Context, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(c, radius).toFloat()
        if (stroke != 0) setStroke(dp(c, 1), stroke)
    }

    fun text(c: Context, s: String, size: Float = 16f, color: Int = INK, bold: Boolean = false) = TextView(c).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.2f)
    }

    fun button(c: Context, s: String, primary: Boolean = true, onClick: () -> Unit) = Button(c).apply {
        text = s; isAllCaps = false; textSize = 16f
        setTextColor(if (primary) Color.WHITE else BLUE)
        background = round(if (primary) BLUE else Color.WHITE, 14, c, if (primary) 0 else BLUE)
        minHeight = dp(c, 48); stateListAnimator = null
        setPadding(dp(c, 16), 0, dp(c, 16), 0)
        setOnClickListener { onClick() }
    }

    fun card(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = round(Color.WHITE, 18, c, 0xFFDBE3EF.toInt())
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16))
    }

    fun lp(c: Context, top: Int = 0, w: Int = LinearLayout.LayoutParams.MATCH_PARENT) =
        LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(c, top) }

    fun row(c: Context, vararg views: View) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(c, 10) })
        }
    }
}
