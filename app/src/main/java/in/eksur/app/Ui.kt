package `in`.eksur.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * EkSur visual language, matched to the website: dark frosted glass
 * cards on a deep blue-black background, sky-blue accent, green play
 * action, rounded corners, compact bottom navigation.
 */
object Ui {
    val BG = Color.parseColor("#05060f")
    val GLASS = Color.parseColor("#141a2e")
    val GLASS_LIGHT = Color.parseColor("#1c2440")
    val ACCENT = Color.parseColor("#53bdeb")
    val GREEN = Color.parseColor("#1db954")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9aa7b4")

    /** Density-independent size in px. All layout sizes go through
     *  this — raw px made cards oversized/inconsistent per device. */
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun background(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.parseColor("#0a1230"), BG, BG)
    )

    fun glassCard(radius: Float = 36f, fill: Int = GLASS): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fill)
            setStroke(2, Color.parseColor("#26304f"))
        }

    fun primaryButton(context: Context, label: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = label
            textSize = 16f
            setTextColor(Color.BLACK)
            isAllCaps = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context,24).toFloat()
                setColor(GREEN)
            }
            setPadding(dp(context,16), dp(context,12), dp(context,16), dp(context,12))
            setOnClickListener { onClick() }
        }

    fun glassButton(context: Context, label: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = label
            textSize = 15f
            setTextColor(TEXT)
            isAllCaps = false
            background = glassCard(dp(context,24).toFloat(), GLASS_LIGHT)
            setPadding(dp(context,16), dp(context,12), dp(context,16), dp(context,12))
            setOnClickListener { onClick() }
        }

    fun input(context: Context, hintText: String): EditText = EditText(context).apply {
        hint = hintText
        textSize = 16f
        setTextColor(TEXT)
        setHintTextColor(MUTED)
        background = glassCard(dp(context,12).toFloat())
        setPadding(dp(context,16), dp(context,12), dp(context,16), dp(context,12))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(context,6), 0, dp(context,6)) }
    }

    fun title(context: Context, value: String, size: Float = 32f): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(TEXT)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    fun subtitle(context: Context, value: String): TextView = TextView(context).apply {
        text = value
        textSize = 15f
        setTextColor(MUTED)
    }

    /** Compact pill bottom navigation like the website. */
    fun bottomNav(
        context: Context,
        active: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = glassCard(64f, GLASS_LIGHT)
            setPadding(dp(context,8), dp(context,6), dp(context,8), dp(context,6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(context,56)
            ).apply { setMargins(0, dp(context,8), 0, 0) }
        }
        for (tab in listOf("Home", "Browse", "Rooms", "Chat")) {
            val isActive = tab == active
            bar.addView(TextView(context).apply {
                text = tab
                contentDescription = tab
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (isActive) Color.BLACK else MUTED)
                if (isActive) {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 48f
                        setColor(ACCENT)
                    }
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                setPadding(dp(context,4), dp(context,6), dp(context,4), dp(context,6))
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
                setOnClickListener { onSelect(tab) }
            })
        }
        return bar
    }
}
