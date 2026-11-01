package org.quietkeys.keyboard

import android.content.Context
import android.media.AudioManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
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
    private var capsLock = false
    private var symbols = false
    private var lastShiftTapTime = 0L

    private lateinit var root: LinearLayout
    private var keyH = 0
    private var letterH = 0
    private var numberH = 0
    private var bottomH = 0

    private val ruLongPress = mapOf("е" to "ё", "ь" to "ъ")

    private val shiftGlyph = "⬆︎"
    private val capsGlyph = "⇪"

    private val vibrator: Vibrator? by lazy {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val audioManager: AudioManager? by lazy {
        getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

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
        capsLock = false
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
            setPadding(dp(1), dp(6), dp(1), dp(44))
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val target = (resources.displayMetrics.heightPixels / 3 * 0.88f).toInt()
        val overhead = dp(10) + (dp(4) + dp(3)) * 5
        keyH = ((target - overhead) / 5).coerceIn(dp(24), dp(42))
        numberH = (keyH * 0.82f).toInt()
        letterH = (numberH * 1.05f).toInt()
        bottomH = (letterH * 1.18f).toInt()
        renderKeys()
        return root
    }

    private fun renderKeys() {
        if (!::root.isInitialized) return
        root.removeAllViews()

        addRow(numberRow, numberH, 20f)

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
            if (i == 2) {
                val left: View = if (!symbols) {
                    val shiftLabel = if (capsLock) capsGlyph else shiftGlyph
                    keyButton(shiftLabel, 24f, special = true) {
                        val now = SystemClock.uptimeMillis()
                        when {
                            capsLock -> {
                                capsLock = false
                                shifted = false
                                lastShiftTapTime = 0L
                            }
                            now - lastShiftTapTime < 300L -> {
                                capsLock = true
                                shifted = false
                                lastShiftTapTime = 0L
                            }
                            else -> {
                                shifted = !shifted
                                lastShiftTapTime = now
                            }
                        }
                        renderKeys()
                    }
                } else {
                    View(this).apply { layoutParams = params(0.95f) }
                }
                line.addView(left, params(0.95f))
            }
            rowText.split(" ").filter { it.isNotBlank() }.forEach { key ->
                val upper = (shifted || capsLock) && !symbols
                val shown = if (upper) key.uppercase(Locale.ROOT) else key
                val alt = if (!symbols && languageIndex == 0) ruLongPress[key] else null
                val altShown =
                    if (alt != null && upper) alt.uppercase(Locale.ROOT) else alt
                val longAction: (() -> Unit)? =
                    if (altShown != null) {
                        {
                            commit(altShown)
                            if (shifted) {
                                shifted = false
                                renderKeys()
                            }
                        }
                    } else {
                        null
                    }
                line.addView(
                    keyButton(labelWithHint(shown, altShown), 21f, longPress = longAction) {
                        commit(shown)
                        if (shifted) {
                            shifted = false
                            renderKeys()
                        }
                    },
                    params(1f)
                )
            }
            if (i == 2) {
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
            params(1.3f, bottomH)
        )
        bottom.addView(
            keyButton("🌐", 22f, special = true) {
                languageIndex = (languageIndex + 1) % languageNames.size
                renderKeys()
            },
            params(1f, bottomH)
        )
        bottom.addView(keyButton(",", 24f) { commit(",") }, params(0.9f, bottomH))
        bottom.addView(keyButton("␣", 20f) { commit(" ") }, params(5f, bottomH))
        bottom.addView(keyButton(".", 24f) { commit(".") }, params(0.9f, bottomH))
        bottom.addView(
            keyButton("↵", 26f, special = true) { handleEnter() },
            params(1.35f, bottomH)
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
                    vibrate()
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

    private fun labelWithHint(main: String, hint: String?): CharSequence {
        if (hint == null) return main
        val combined = "$main$hint"
        val start = main.length
        return SpannableString(combined).apply {
            setSpan(RelativeSizeSpan(0.55f), start, combined.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(SuperscriptSpan(), start, combined.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                ForegroundColorSpan(Color.rgb(150, 150, 158)),
                start,
                combined.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun keyButton(
        label: CharSequence,
        size: Float,
        special: Boolean = false,
        longPress: (() -> Unit)? = null,
        action: () -> Unit
    ): Button {
        val button = Button(this)
        button.text = label
        button.isAllCaps = false
        button.textSize = size
        button.typeface =
            if (special) Typeface.DEFAULT
            else Typeface.create("sans-serif-light", Typeface.NORMAL)
        button.stateListAnimator = null
        val isShiftKey = label == shiftGlyph || label == capsGlyph
        button.setTextColor(
            if (isShiftKey && (shifted || capsLock)) Color.rgb(91, 153, 255)
            else Color.rgb(245, 245, 250)
        )
        val bg = GradientDrawable()
        if (special) {
            bg.setColor(Color.rgb(24, 24, 27))
        } else {
            bg.setColor(Color.rgb(54, 54, 58))
        }
        bg.cornerRadius = dp(13) * 0.9f
        button.background = bg
        button.minHeight = 0
        button.minimumHeight = 0
        button.minWidth = 0
        button.setPadding(dp(1), 0, dp(1), 0)
        button.layoutParams = LinearLayout.LayoutParams(0, letterH, 1f).apply {
            setMargins(dp(1), dp(2), dp(1), dp(2))
        }
        val handled = BooleanArray(1)
        var longRunnable: Runnable? = null
        button.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    vibrate()
                    handled[0] = false
                    if (longPress != null) {
                        val r = Runnable {
                            longPress()
                            handled[0] = true
                        }
                        longRunnable = r
                        repeatHandler.postDelayed(r, 260L)
                    } else {
                        action()
                        handled[0] = true
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    longRunnable?.let { repeatHandler.removeCallbacks(it) }
                    if (!handled[0]) action()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    longRunnable?.let { repeatHandler.removeCallbacks(it) }
                    true
                }
                else -> false
            }
        }
        return button
    }

    private fun params(weight: Float, h: Int = letterH): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, h, weight).apply {
            setMargins(dp(1), dp(2), dp(1), dp(2))
        }

    private fun handleEnter() {
        val connection = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val imeOptions = info?.imeOptions ?: 0
        val inputType = info?.inputType ?: 0

        val isMultiline =
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
                (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val action = imeOptions and EditorInfo.IME_MASK_ACTION

        if (isMultiline || noEnterAction ||
            action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            connection.commitText("\n", 1)
        } else {
            connection.performEditorAction(action)
        }
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun vibrate() {
        // Не вибрируем только в полностью беззвучном режиме; в режиме вибро — работает.
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return

        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Лёгкое, мягкое нажатие: короткий тик с небольшой амплитудой.
            v.vibrate(VibrationEffect.createOneShot(8L, 18))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(8L)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
