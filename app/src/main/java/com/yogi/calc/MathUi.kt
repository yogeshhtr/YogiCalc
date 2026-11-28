package com.yogi.calc

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray

/** Small saved settings and lists. */
object Store {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        sp = c.getSharedPreferences("yogicalc", Context.MODE_PRIVATE)
    }

    fun int(k: String, d: Int = 0) = sp.getInt(k, d)
    fun setInt(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    fun str(k: String, d: String = "") = sp.getString(k, d) ?: d
    fun setStr(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun bool(k: String, d: Boolean = false) = sp.getBoolean(k, d)
    fun setBool(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    fun list(k: String): MutableList<String> {
        val out = ArrayList<String>()
        try {
            val a = JSONArray(sp.getString(k, "[]"))
            for (i in 0 until a.length()) out.add(a.getString(i))
        } catch (_: Exception) {}
        return out
    }

    fun setList(k: String, v: List<String>) {
        val a = JSONArray()
        v.forEach { a.put(it) }
        sp.edit().putString(k, a.toString()).apply()
    }
}

/** The formula box that the little math keys type into. */
object Focus {
    var last: EditText? = null
}

fun insertAt(e: EditText, s: String) {
    val st = maxOf(0, minOf(e.selectionStart, e.selectionEnd))
    val en = maxOf(e.selectionStart, e.selectionEnd).coerceAtLeast(st)
    e.text.replace(st, en, s)
    e.setSelection((st + s.length).coerceAtMost(e.text.length))
}

fun backspace(e: EditText) {
    val st = e.selectionStart
    val en = e.selectionEnd
    if (st != en && st >= 0) { e.text.delete(minOf(st, en), maxOf(st, en)); return }
    if (st <= 0) return
    // remove a whole function name with its bracket: "sin(" at once
    val before = e.text.substring(0, st)
    val m = Regex("([a-zA-Z]+\\()$").find(before)
    val cut = m?.value?.length ?: 1
    e.text.delete(st - cut, st)
}

/** A text box for formulas: no autocorrect or capitals, with a live pretty preview under it. */
fun Context.mathInput(hintText: String, value: String = "", preview: Boolean = true, onChange: ((String) -> Unit)? = null): LinearLayout {
    val box = vbox().lin(t = dp(4), b = dp(4))
    val e = EditText(this)
    e.hint = hintText
    e.setText(value)
    e.setHintTextColor(C.SUB)
    e.setTextColor(C.TEXT)
    e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
    e.typeface = Typeface.MONOSPACE
    e.background = rounded(C.CARD2, dpf(14f))
    e.setPadding(dp(14), dp(12), dp(14), dp(12))
    e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    e.setSingleLine(true)
    e.setOnFocusChangeListener { _, has -> if (has) Focus.last = e }
    box.addView(e, LinearLayout.LayoutParams(MATCH, WRAP))
    val pv = label("", 15f, C.ACCENT2)
    pv.setPadding(dp(6), dp(3), dp(6), 0)
    if (preview) box.addView(pv)
    fun upd() {
        val t = e.text.toString()
        pv.text = if (t.isBlank()) "" else "= " + Show.prettyText(t)
        pv.visibility = if (t.isBlank()) View.GONE else View.VISIBLE
        onChange?.invoke(t)
    }
    e.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) = upd()
    })
    upd()
    box.tag = e
    return box
}

/** The EditText inside a [mathInput]. */
val LinearLayout.edit: EditText get() = tag as EditText
val LinearLayout.value: String get() = (tag as EditText).text.toString().trim()

/** A row of math keys that type into whichever formula box was used last. */
fun Context.mathKeys(): View {
    val keys = listOf(
        "x" to "x", "^" to "^", "x²" to "^2", "√" to "sqrt(", "(" to "(", ")" to ")", "π" to "pi", "e" to "e",
        "sin" to "sin(", "cos" to "cos(", "tan" to "tan(", "ln" to "ln(", "log" to "log(", "eˣ" to "exp(",
        "|x|" to "abs(", "∞" to "inf", "×" to "*", "÷" to "/", "n" to "n", "y" to "y", "t" to "t", "," to ",", "⌫" to ""
    )
    val row = hbox()
    row.setPadding(dp(14), dp(2), dp(14), dp(2))
    for ((lab, ins) in keys) {
        val k = label(lab, 16f, if (lab == "⌫") C.RED else C.TEXT, true)
        k.gravity = Gravity.CENTER
        k.minWidth = dp(44)
        k.background = ripple(C.KEY_FN, 12f)
        k.setPadding(dp(10), dp(9), dp(10), dp(9))
        k.setOnClickListener {
            val e = Focus.last ?: return@setOnClickListener
            k.tick()
            if (lab == "⌫") backspace(e) else insertAt(e, ins)
            e.requestFocus()
        }
        row.addView(k, LinearLayout.LayoutParams(WRAP, WRAP).also { it.setMargins(0, 0, dp(6), 0) })
    }
    return hscroll(row)
}

/** Result card: a title, a big answer, and optional extra lines. Tap to copy the answer. */
fun Context.answerCard(title: String, answer: String, lines: List<Pair<String, String>> = emptyList(), color: Int = C.ACCENT): View {
    val c = card(C.CARD2)
    c.addView(label(title, 13f, C.SUB, true))
    val big = label(answer, 26f, color, true)
    big.setTextIsSelectable(true)
    c.addView(big.lin(t = dp(4), b = dp(4)))
    for ((k, v) in lines) c.addView(resultRow(k, v))
    c.setOnClickListener { copy(answer) }
    return c
}

fun Context.errorCard(msg: String): View {
    val c = card(0x33FF8A8A)
    c.addView(label("⚠️  $msg", 15f, C.TEXT))
    return c
}

fun Context.note(s: String): TextView = label(s, 13f, C.SUB).apply { setPadding(dp(22), dp(2), dp(22), dp(6)) }

fun Context.fieldLabel(s: String): TextView = label(s, 13f, C.SUB, true).apply { setPadding(dp(4), dp(8), 0, 0) }

/** Monospace block for matrices and tables. */
fun Context.mono(s: String, size: Float = 14f, color: Int = C.TEXT): TextView = label(s, size, color).apply {
    typeface = Typeface.MONOSPACE
    setTextIsSelectable(true)
}
