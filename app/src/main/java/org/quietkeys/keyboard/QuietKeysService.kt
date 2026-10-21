package org.quietkeys.keyboard

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import java.util.Locale

class QuietKeysService : InputMethodService() {

    private var languageIndex = 0
    private var shifted = false
    private var symbols = false

    private lateinit var root: LinearLayout
    private var keyH = 0

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var deleteRunnable: Runnable? = null

    private val languageNames = listOf("Русский", "English", "Ελληνικά")

    private val ru = listOf(
        "й ц у к е н г ш щ з х",
        "ф ы в а п р о л д ж э",
        "я ч с м и т ь б ю"
    )
    private val en = listOf(
        "q w e r t y u i o p",
        "a s d f g h j k l",
        "z x c v b n m"
    )
    private val el = listOf(
        "; ς ε ρ τ υ θ ι ο π",
        "α σ δ φ γ η ξ κ λ",
        "ζ χ ψ ω β ν μ"
    )
    private val numberRow = "1 2 3 4 5 6 7 8 9 0"

    override fun onCreateInputView(): View {
        languageIndex = 0
        shifted = false
        symbols = false
        return buildKeyboard()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopDelete()
        super.onFinishInputView(finishingInput)
    }

    private fun buildKeyboard(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(28))
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val target = resources.displayMetrics.heightPixels / 3
        val overhead = dp(10) + (dp(4) + dp(3)) * 5
        keyH = ((target - overhead) / 5).coerceIn(dp(28), dp(46))
        renderKeys()
        return root
    }

    private fun renderKeys() {
        if (!::root.isInitialized) return
        root.removeAllViews()

        addRow(numberRow, (keyH * 0.66f).toInt(), 16f)

        val rows = if (!symbols) {
            when (languageIndex) {
                0 -> ru
                1 -> en
                else -> el
            }
        } else {
            listOf(
                "@ # \$ % & - + ( ) /",
                "* \" ' : ; ! ?",
                "= _ \\ | ~ < >"
            )
        }

        rows.forEachIndexed { i, rowText ->
            val line = newRow()
            if (!symbols && i == 2) {
                line.addView(
                    keyButton("⇧", 27f, special = true) {
                        shifted = !shifted
                        renderKeys()
                    },
                    params(0.95f)
                )
            }
            rowText.split(" ").filter { it.isNotBlank() }.forEach { key ->
                val shown = if (!shifted || symbols) key else key.uppercase(Locale.ROOT)
                line.addView(
                    keyButton(shown, 25f) {
                        commit(shown)
                        if (shifted) {
                            shifted = false
                            renderKeys()
                        }
                    },
                    params(1f)
                )
            }
            if (!symbols && i == 2) {
                line.addView(backspaceButton(), params(1.05f))
            }
            root.addView(line)
        }

        val bottom = newRow()
        bottom.addView(
            keyButton("!#1", 18f, special = true) {
                symbols = !symbols
                renderKeys()
            },
            params(1.3f)
        )
        bottom.addView(
            keyButton("◎", 24f, special = true) {
                languageIndex = (languageIndex + 1) % languageNames.size
                renderKeys()
            },
            params(1f)
        )
        bottom.addView(keyButton(",", 24f) { commit(",") }, params(0.9f))
        bottom.addView(keyButton("␣", 20f) { commit(" ") }, params(5f))
        bottom.addView(keyButton(".", 24f) { commit(".") }, params(0.9f))
        bottom.addView(
            keyButton("↵", 26f, special = true) { handleEnter() },
            params(1.35f)
        )
        root.addView(bottom)
    }

    private fun addRow(text: String, rowH: Int, size: Float) {
        val line = newRow()
        text.split(" ").forEach { key ->
            line.addView(keyButton(key, size) { commit(key) }, params(1f, rowH))
        }
        root.addView(line)
    }

    private fun backspaceButton(): Button {
        val button = keyButton("⌫", 24f, special = true) { }
        button.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startDelete()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopDelete()
                    true
                }
                else -> false
            }
        }
        return button
    }

    private fun startDelete() {
        stopDelete()
        currentInputConnection?.deleteSurroundingText(1, 0)
        deleteRunnable = object : Runnable {
            var delay = 190L
            override fun run() {
                currentInputConnection?.deleteSurroundingText(1, 0)
                delay = (delay * 82 / 100).coerceAtLeast(35L)
                repeatHandler.postDelayed(this, delay)
            }
        }
        repeatHandler.postDelayed(deleteRunnable!!, 350L)
    }

    private fun stopDelete() {
        deleteRunnable?.let { repeatHandler.removeCallbacks(it) }
        deleteRunnable = null
    }

    private fun newRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(4) }
    }

    private fun keyButton(
        label: String,
        size: Float,
        special: Boolean = false,
        action: () -> Unit
    ): Button {
        val button = Button(this)
        button.text = label
        button.isAllCaps = false
        button.textSize = size
        button.typeface = Typeface.DEFAULT
        button.stateListAnimator = null
        button.setTextColor(
            if (label == "⇧" && shifted) Color.rgb(91, 153, 255)
            else Color.rgb(245, 245, 250)
        )
        val bg = GradientDrawable()
        if (special) {
            bg.setColor(Color.rgb(24, 24, 27))
        } else {
            bg.setColor(Color.rgb(54, 54, 58))
        }
        bg.cornerRadius = dp(13).toFloat()
        button.background = bg
        button.minHeight = 0
        button.minimumHeight = 0
        button.minWidth = 0
        button.setPadding(dp(1), 0, dp(1), 0)
        button.layoutParams = LinearLayout.LayoutParams(0, keyH, 1f).apply {
            setMargins(dp(3), dp(2), dp(3), dp(2))
        }
        button.setOnClickListener { action() }
        return button
    }

    private fun params(weight: Float, h: Int = keyH): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, h, weight).apply {
            setMargins(dp(3), dp(2), dp(3), dp(2))
        }

    private fun handleEnter() {
        val connection = currentInputConnection ?: return
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and 0xFF
        if (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.commitText("\n", 1)
        } else {
            connection.performEditorAction(action)
        }
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
