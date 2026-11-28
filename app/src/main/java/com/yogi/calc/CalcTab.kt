package com.yogi.calc

import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** The calculator: basic + scientific keys, live answer, exact forms, history, memory and easy forms. */
class CalcTab(private val a: MainActivity) {
    private lateinit var display: EditText
    private lateinit var preview: TextView
    private lateinit var result: TextView
    private lateinit var extra: TextView
    private var justEvaluated = false
    private var lastValue: Double? = null
    private var lastText = ""
    private var showMode = 0   // 0 decimal · 1 exact · 2 engineering

    private class Key(val label: String, val kind: Int, val long: (() -> Unit)? = null, val action: () -> Unit)

    private companion object {
        const val DIGIT = 0
        const val FN = 1
        const val OP = 2
        const val EQ = 3
        const val CLR = 4
        const val EASY = 5
    }

    fun build(): View {
        val root = a.vbox()
        root.setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(4))

        // ---- top bar
        val top = a.hbox()
        top.addView(a.label("Yogi Calc", 19f, C.TEXT, true).lin(0, WRAP, 1f, l = a.dp(6)))
        val degChip = topChip(if (Engine.ev.deg) "DEG" else "RAD", C.ACCENT2)
        degChip.setOnClickListener {
            Engine.setDeg(!Engine.ev.deg)
            degChip.text = if (Engine.ev.deg) "DEG" else "RAD"
            degChip.tick()
            livePreview()
        }
        top.addView(degChip)
        val sciChip = topChip(if (Store.bool("sci", true)) "SCI" else "BASIC", C.ACCENT)
        sciChip.setOnClickListener {
            Store.setBool("sci", !Store.bool("sci", true))
            a.show(0)
        }
        top.addView(sciChip)
        top.addView(topChip("🕘", C.TEXT).also { it.setOnClickListener { historySheet() } })
        top.addView(topChip("📦", C.TEXT).also { it.setOnClickListener { memorySheet() } })
        top.addView(topChip("?", C.TEXT).also { it.setOnClickListener { helpSheet() } })
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        // ---- display
        val disp = a.vbox()
        disp.background = rounded(0x33000000, a.dpf(20f), a.dp(1), C.LINE)
        disp.setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8))
        display = EditText(a)
        display.showSoftInputOnFocus = false
        display.background = null
        display.setTextColor(C.TEXT)
        display.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        display.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        display.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        display.minLines = 1
        display.maxLines = 3
        display.setPadding(0, 0, 0, 0)
        display.hint = "0"
        display.setHintTextColor(C.SUB)
        disp.addView(display, LinearLayout.LayoutParams(MATCH, WRAP))
        preview = a.label("", 16f, C.SUB)
        preview.gravity = Gravity.END
        disp.addView(preview, LinearLayout.LayoutParams(MATCH, WRAP))
        result = a.label("", 30f, C.ACCENT, true)
        result.gravity = Gravity.END
        result.setTextIsSelectable(true)
        result.visibility = View.GONE
        disp.addView(result, LinearLayout.LayoutParams(MATCH, WRAP))
        extra = a.label("", 13f, C.SUB)
        extra.gravity = Gravity.END
        extra.visibility = View.GONE
        disp.addView(extra, LinearLayout.LayoutParams(MATCH, WRAP))

        val acts = a.hbox()
        acts.gravity = Gravity.END
        acts.addView(miniAct("S⇔D") { cycleShow(1) })
        acts.addView(miniAct("ENG") { cycleShow(2) })
        acts.addView(miniAct("📋 Copy") { lastValue?.let { a.copy(Show.num(it)) } ?: a.copy(result.text.toString()) })
        disp.addView(acts, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(disp, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(6), 0, a.dp(6)) })

        display.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val t = s?.toString() ?: ""
                display.setTextSize(TypedValue.COMPLEX_UNIT_SP, when { t.length < 14 -> 30f; t.length < 22 -> 24f; else -> 19f })
                Store.setStr("expr", t)
                livePreview()
            }
        })

        // ---- keys
        val pad = a.vbox()
        if (Store.bool("sci", true)) for (row in sciRows()) pad.addView(rowView(row, true), LinearLayout.LayoutParams(MATCH, 0, 0.82f))
        for (row in basicRows()) pad.addView(rowView(row, false), LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(pad, LinearLayout.LayoutParams(MATCH, 0, 1f))

        display.setText(Store.str("expr"))
        display.setSelection(display.text.length)
        display.requestFocus()
        return root
    }

    private fun topChip(s: String, color: Int): TextView = a.label(s, 13f, color, true).apply {
        gravity = Gravity.CENTER
        background = a.ripple(C.CARD2, 12f)
        setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6))
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).also { it.setMargins(a.dp(5), 0, 0, 0) }
    }

    private fun miniAct(s: String, onClick: () -> Unit): TextView = a.label(s, 12f, C.ACCENT2, true).apply {
        background = a.ripple(0x00000000, 10f)
        setPadding(a.dp(8), a.dp(4), a.dp(8), a.dp(2))
        setOnClickListener { tick(); onClick() }
    }

    // ------------------------------------------------------------ keys

    private fun sciRows(): List<List<Key>> = listOf(
        listOf(
            Key("∫dx", EASY) { easyIntegral() }, Key("d/dx", EASY) { easyDerivative() }, Key("Σ", EASY) { easySum() },
            Key("lim", EASY) { easyLimit() }, Key("x=?", EASY) { easySolve() }, Key("ƒ…", EASY) { moreMenu() }
        ),
        listOf(
            Key("sin", FN) { put("sin(") }, Key("cos", FN) { put("cos(") }, Key("tan", FN) { put("tan(") },
            Key("ln", FN) { put("ln(") }, Key("log", FN) { put("log(") }, Key("√", FN) { put("√(") }
        ),
        listOf(
            Key("sin⁻¹", FN) { put("asin(") }, Key("cos⁻¹", FN) { put("acos(") }, Key("tan⁻¹", FN) { put("atan(") },
            Key("eˣ", FN) { put("e^(") }, Key("10ˣ", FN) { put("10^(") }, Key("∛", FN) { put("cbrt(") }
        ),
        listOf(
            Key("x²", FN) { put("²") }, Key("xʸ", FN) { put("^") }, Key("x⁻¹", FN) { put("⁻¹") },
            Key("n!", FN) { put("!") }, Key("nCr", FN) { put("nCr(") }, Key("|x|", FN) { put("abs(") }
        ),
        listOf(
            Key("π", FN) { put("π") }, Key("e", FN) { put("e") }, Key("×10ˣ", FN) { put("E") },
            Key("x", FN) { put("x") }, Key(",", FN) { put(",") }, Key("＝", FN) { put("=") }
        )
    )

    private fun basicRows(): List<List<Key>> = listOf(
        listOf(Key("(", OP) { put("(") }, Key(")", OP) { put(")") }, Key("%", OP) { put("%") }, Key("Ans", OP) { put("Ans") },
            Key("⌫", CLR, long = { clearAll() }) { backspace(display); clearResult() }),
        listOf(Key("7", DIGIT) { put("7") }, Key("8", DIGIT) { put("8") }, Key("9", DIGIT) { put("9") }, Key("÷", OP) { put("÷") },
            Key("AC", CLR) { clearAll() }),
        listOf(Key("4", DIGIT) { put("4") }, Key("5", DIGIT) { put("5") }, Key("6", DIGIT) { put("6") }, Key("×", OP) { put("×") },
            Key("^", OP) { put("^") }),
        listOf(Key("1", DIGIT) { put("1") }, Key("2", DIGIT) { put("2") }, Key("3", DIGIT) { put("3") }, Key("−", OP) { put("−") },
            Key("√", OP) { put("√(") }),
        listOf(Key("0", DIGIT) { put("0") }, Key(".", DIGIT) { put(".") }, Key("π", OP) { put("π") }, Key("+", OP) { put("+") },
            Key("=", EQ) { equals() })
    )

    private fun rowView(keys: List<Key>, small: Boolean): LinearLayout {
        val row = a.hbox()
        for (k in keys) {
            val (bg, fg) = when (k.kind) {
                DIGIT -> C.KEY to C.TEXT
                FN -> C.KEY_FN to C.TEXT
                OP -> C.KEY_OP to C.ACCENT
                EQ -> C.ACCENT to C.BG
                CLR -> 0xFF5A2A38.toInt() to 0xFFFFC2C2.toInt()
                else -> 0xFF1F4A4F.toInt() to C.ACCENT2
            }
            val size = when {
                k.kind == DIGIT || k.kind == EQ -> 24f
                small -> if (k.label.length > 3) 13f else 16f
                else -> if (k.label.length > 2) 16f else 22f
            }
            val v = a.label(k.label, size, fg, k.kind != DIGIT)
            v.gravity = Gravity.CENTER
            v.background = a.ripple(bg, 14f)
            v.setOnClickListener { v.tick(); k.action() }
            k.long?.let { l -> v.setOnLongClickListener { v.tick(); l(); true } }
            row.addView(v, LinearLayout.LayoutParams(0, MATCH, 1f).also { it.setMargins(a.dp(3), a.dp(3), a.dp(3), a.dp(3)) })
        }
        return row
    }

    // ------------------------------------------------------------ typing

    private fun startsWithOperator(s: String) = s.isNotEmpty() && (s[0] in "+−-×÷*/^!%²⁻" || s == "E")

    private fun put(s: String) {
        if (justEvaluated) {
            justEvaluated = false
            if (startsWithOperator(s)) display.setText("Ans") else display.setText("")
            display.setSelection(display.text.length)
            clearResult()
        }
        insertAt(display, s)
    }

    private fun clearAll() {
        display.setText("")
        justEvaluated = false
        clearResult()
    }

    private fun clearResult() {
        result.visibility = View.GONE
        extra.visibility = View.GONE
        lastValue = null
    }

    private val heavy = Regex("\\b(int|sum|prod|lim|der|der2|solve)\\(")

    private fun livePreview() {
        if (justEvaluated) return
        val t = display.text.toString()
        preview.text = ""
        if (t.isBlank()) return
        if (t.contains('=')) { preview.text = "press = to solve"; return }
        if (heavy.containsMatchIn(t)) { preview.text = "press = to work it out"; return }
        try {
            val v = Engine.ev.eval(Engine.ev.parse(t))
            if (!v.isNaN()) preview.text = "= " + Show.grouped(v)
        } catch (_: Exception) {
        } catch (_: StackOverflowError) {
        }
    }

    private fun equals() {
        val t = display.text.toString()
        if (t.isBlank()) return
        try {
            val out = Engine.run(t)
            lastValue = out.value
            lastText = out.text
            showMode = 0
            showResult()
            Engine.addHistory(t, out.text)
            val notes = ArrayList<String>()
            if (out.note.isNotEmpty()) notes.add(out.note)
            out.value?.let { v -> Units.exactForm(v)?.let { notes.add("Exact: $it") } }
            extra.text = notes.joinToString("  ·  ")
            extra.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
            preview.text = ""
            justEvaluated = true
        } catch (e: CalcError) {
            showError(e.message ?: "Error")
        } catch (e: StackOverflowError) {
            showError("Too deep (a function calls itself?)")
        } catch (e: Exception) {
            showError("Can't work that out")
        }
    }

    private fun showError(msg: String) {
        result.text = "⚠ $msg"
        result.setTextColor(C.RED)
        result.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        result.visibility = View.VISIBLE
        extra.visibility = View.GONE
        lastValue = null
    }

    private fun showResult() {
        val v = lastValue
        result.setTextColor(C.ACCENT)
        val txt = if (v == null) lastText else when (showMode) {
            1 -> Units.exactForm(v) ?: Units.toFraction(v)?.let { (p, q) -> if (q == 1L) "$p" else "$p/$q" } ?: lastText
            2 -> eng(v)
            else -> lastText
        }
        result.text = txt
        result.setTextSize(TypedValue.COMPLEX_UNIT_SP, when { txt.length < 14 -> 32f; txt.length < 24 -> 24f; else -> 18f })
        result.visibility = View.VISIBLE
    }

    private fun cycleShow(mode: Int) {
        if (lastValue == null) return
        showMode = if (showMode == mode) 0 else mode
        showResult()
    }

    /** Engineering notation: exponent is a multiple of 3 (12.5E3). */
    private fun eng(v: Double): String {
        if (v == 0.0 || v.isNaN() || v.isInfinite()) return Show.num(v)
        val e = (floor(log10(abs(v)) / 3) * 3).toInt()
        val m = v / 10.0.pow(e)
        val prefix = mapOf(-12 to "p", -9 to "n", -6 to "µ", -3 to "m", 3 to "k", 6 to "M", 9 to "G", 12 to "T")[e]
        val ms = String.format(Locale.US, "%.6f", m).trimEnd('0').trimEnd('.')
        return if (e == 0) ms else "${ms}E$e" + (prefix?.let { "  ($ms $it)" } ?: "")
    }

    // ------------------------------------------------------------ easy forms

    private fun dialog(title: String, body: View, build: () -> String?) {
        val d = AlertDialog.Builder(a)
            .setTitle(title)
            .setView(a.padded(body))
            .setPositiveButton("= Answer", null)
            .setNeutralButton("Insert", null)
            .setNegativeButton("Cancel", null)
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val s = try { build() } catch (e: CalcError) { a.toast(e.message ?: "Error"); null }
                if (s != null) { d.dismiss(); putFresh(s); equals() }
            }
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val s = try { build() } catch (e: CalcError) { a.toast(e.message ?: "Error"); null }
                if (s != null) { d.dismiss(); put(s) }
            }
        }
        d.show()
    }

    private fun putFresh(s: String) {
        if (justEvaluated || display.text.isBlank()) {
            display.setText(s)
            display.setSelection(s.length)
            justEvaluated = false
        } else insertAt(display, s)
    }

    private fun need(box: LinearLayout, what: String): String {
        val v = box.value
        if (v.isEmpty()) throw CalcError("Fill in $what")
        return v
    }

    private fun easyIntegral() {
        val body = a.vbox()
        body.addView(a.label("∫ from a to b of f(x) dx. Use ∞ or inf for infinity.", 13f, C.SUB))
        body.addView(a.fieldLabel("f(x) — the formula"))
        val f = a.mathInput("e.g. x^2*sin(x)", Store.str("e_int_f"))
        body.addView(f)
        val row = a.hbox()
        val lo = a.mathInput("from a", Store.str("e_int_a", "0"), preview = false)
        val hi = a.mathInput("to b", Store.str("e_int_b", "1"), preview = false)
        row.addView(lo, LinearLayout.LayoutParams(0, WRAP, 1f).also { it.setMargins(0, 0, a.dp(6), 0) })
        row.addView(hi, LinearLayout.LayoutParams(0, WRAP, 1f))
        body.addView(row)
        val live = a.label("", 15f, C.ACCENT)
        body.addView(live)
        body.addView(a.mathKeys())
        val upd = {
            live.text = try {
                val node = Engine.ev.parse("int(${f.value}, x, ${lo.value}, ${hi.value})")
                "≈ " + Show.num(Engine.ev.eval(node), 10)
            } catch (_: Exception) { "" }
        }
        listOf(f, lo, hi).forEach { it.edit.setOnFocusChangeListener { _, has -> if (has) { Focus.last = it.edit } else { upd() } } }
        upd()
        dialog("∫  Integral", body) {
            Store.setStr("e_int_f", f.value); Store.setStr("e_int_a", lo.value); Store.setStr("e_int_b", hi.value)
            "int(${need(f, "the formula")}, x, ${need(lo, "a")}, ${need(hi, "b")})"
        }
    }

    private fun easyDerivative() {
        val body = a.vbox()
        body.addView(a.label("Slope of f(x) at a point. The exact formula of the derivative is shown too.", 13f, C.SUB))
        body.addView(a.fieldLabel("f(x)"))
        val sym = a.label("", 15f, C.ACCENT2)
        val f = a.mathInput("e.g. x^3*ln(x)", Store.str("e_der_f")) { t ->
            sym.text = try {
                val d = Sym.diff(Engine.ev.parse(t), "x")
                "f′(x) = " + Show.pretty(d)
            } catch (e: Exception) { "" }
        }
        body.addView(f)
        body.addView(sym)
        body.addView(a.fieldLabel("at x ="))
        val at = a.mathInput("e.g. 2", Store.str("e_der_at", "1"), preview = false)
        body.addView(at)
        var second = false
        val chips = a.hbox()
        val c1 = a.chip("1st derivative", true) {}
        val c2 = a.chip("2nd derivative", false) {}
        c1.setOnClickListener { second = false; c1.background = a.ripple(C.ACCENT, 14f); c2.background = a.ripple(C.CARD2, 14f) }
        c2.setOnClickListener { second = true; c2.background = a.ripple(C.ACCENT, 14f); c1.background = a.ripple(C.CARD2, 14f) }
        chips.addView(c1); chips.addView(c2)
        body.addView(chips)
        body.addView(a.mathKeys())
        dialog("d/dx  Derivative", body) {
            Store.setStr("e_der_f", f.value); Store.setStr("e_der_at", at.value)
            "${if (second) "der2" else "der"}(${need(f, "the formula")}, x, ${need(at, "the point")})"
        }
    }

    private fun easySum() {
        val body = a.vbox()
        body.addView(a.label("Σ adds f(n) for n = from … to. Use ∞ for an infinite series.", 13f, C.SUB))
        body.addView(a.fieldLabel("f(n)"))
        val f = a.mathInput("e.g. 1/n^2", Store.str("e_sum_f"))
        body.addView(f)
        val row = a.hbox()
        val lo = a.mathInput("n from", Store.str("e_sum_a", "1"), preview = false)
        val hi = a.mathInput("to", Store.str("e_sum_b", "10"), preview = false)
        row.addView(lo, LinearLayout.LayoutParams(0, WRAP, 1f).also { it.setMargins(0, 0, a.dp(6), 0) })
        row.addView(hi, LinearLayout.LayoutParams(0, WRAP, 1f))
        body.addView(row)
        var product = false
        val chips = a.hbox()
        val c1 = a.chip("Σ sum", true) {}
        val c2 = a.chip("Π product", false) {}
        c1.setOnClickListener { product = false; c1.background = a.ripple(C.ACCENT, 14f); c2.background = a.ripple(C.CARD2, 14f) }
        c2.setOnClickListener { product = true; c2.background = a.ripple(C.ACCENT, 14f); c1.background = a.ripple(C.CARD2, 14f) }
        chips.addView(c1); chips.addView(c2)
        body.addView(chips)
        body.addView(a.mathKeys())
        dialog("Σ  Sum / Π Product", body) {
            Store.setStr("e_sum_f", f.value); Store.setStr("e_sum_a", lo.value); Store.setStr("e_sum_b", hi.value)
            "${if (product) "prod" else "sum"}(${need(f, "the formula")}, n, ${need(lo, "from")}, ${need(hi, "to")})"
        }
    }

    private fun easyLimit() {
        val body = a.vbox()
        body.addView(a.label("lim f(x) as x → a. a can be ∞ or −∞.", 13f, C.SUB))
        body.addView(a.fieldLabel("f(x)"))
        val f = a.mathInput("e.g. sin(x)/x", Store.str("e_lim_f"))
        body.addView(f)
        body.addView(a.fieldLabel("x →"))
        val at = a.mathInput("e.g. 0", Store.str("e_lim_a", "0"), preview = false)
        body.addView(at)
        body.addView(a.mathKeys())
        dialog("lim  Limit", body) {
            Store.setStr("e_lim_f", f.value); Store.setStr("e_lim_a", at.value)
            "lim(${need(f, "the formula")}, x, ${need(at, "the point")})"
        }
    }

    private fun easySolve() {
        val body = a.vbox()
        body.addView(a.label("Type an equation in x. Every real solution is found.", 13f, C.SUB))
        val eq = a.mathInput("e.g. x^3 - 2x = 5", Store.str("e_solve"))
        body.addView(eq)
        body.addView(a.mathKeys())
        dialog("x = ?  Solve", body) {
            Store.setStr("e_solve", eq.value)
            val s = need(eq, "the equation")
            if (!s.contains('=')) "$s = 0" else s
        }
    }

    private fun moreMenu() {
        val items = ArrayList<Pair<String, String>>()
        Engine.ev.fns.values.forEach { f -> items.add("📦 ${f.text}" to f.text.substringBefore('(') + "(") }
        Engine.ev.vars.keys.filter { it != "Ans" }.sorted().forEach { items.add("📦 $it = ${Show.num(Engine.ev.vars[it]!!, 8)}" to it) }
        items += listOf(
            "y  (variable)" to "y", "a  (variable)" to "a", "b  (variable)" to "b", "n  (variable)" to "n",
            "°  degrees, e.g. sin(30°) in RAD" to "°",
            "sinh" to "sinh(", "cosh" to "cosh(", "tanh" to "tanh(", "asinh" to "asinh(", "acosh" to "acosh(", "atanh" to "atanh(",
            "sec · csc · cot" to "sec(", "atan2(y, x)" to "atan2(",
            "nPr  permutations" to "nPr(", "gcd  greatest common divisor" to "gcd(", "lcm  least common multiple" to "lcm(",
            "mod(a, b)  remainder" to "mod(", "round(x, digits)" to "round(", "floor" to "floor(", "ceil" to "ceil(",
            "frac  fractional part" to "frac(", "sign" to "sign(",
            "min(a, b, …)" to "min(", "max(a, b, …)" to "max(", "mean(a, b, …)" to "mean(",
            "root(x, n)  n-th root" to "root(", "log(x, base)" to "log(", "log2" to "log2(", "exp" to "exp(",
            "gamma  Γ(x)" to "gamma(", "beta(a, b)" to "beta(", "erf  error function" to "erf(",
            "ncdf(x, mean, sd)  normal probability" to "ncdf(", "hypot(a, b, …)" to "hypot(",
            "deg(rad→°)" to "deg(", "rad(°→rad)" to "rad(", "rand()  random 0–1" to "rand()", "randint(a, b)" to "randint(",
            "if(cond, a, b)" to "if(", "φ golden ratio" to "phi", "g0 = 9.80665 m/s²" to "g0", "c0 = speed of light" to "c0"
        )
        AlertDialog.Builder(a)
            .setTitle("More functions & names")
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> put(items[i].second) }
            .show()
    }

    // ------------------------------------------------------------ sheets

    private fun historySheet() {
        val body = a.vbox()
        if (Engine.history.isEmpty()) body.addView(a.label("Nothing yet. Your sums appear here.", 14f, C.SUB))
        var dlg: AlertDialog? = null
        for (h in Engine.history) {
            val parts = h.split('\u0001')
            val row = a.vbox()
            row.background = a.ripple(C.CARD, 12f)
            row.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8))
            row.addView(a.label(parts[0], 14f, C.SUB))
            row.addView(a.label(parts.getOrElse(1) { "" }, 17f, C.ACCENT, true))
            row.setOnClickListener {
                display.setText(parts[0])
                display.setSelection(display.text.length)
                justEvaluated = false
                clearResult()
                dlg?.dismiss()
            }
            body.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(3), 0, a.dp(3)) })
        }
        if (Engine.history.isNotEmpty()) body.addView(a.pill("Clear history", C.KEY_OP) {
            Engine.clearHistory(); dlg?.dismiss(); a.toast("History cleared")
        }.lin(t = a.dp(10)))
        dlg = a.sheet("🕘 History", body)
    }

    private fun memorySheet() {
        val body = a.vbox()
        body.addView(a.label("Save a value:  a = 5   ·   rate = 13%\nMake a function:  f(x) = x^2 + 1   or   area(r) = pi r^2\nThen use them anywhere. Long-press to delete.", 13f, C.SUB))
        var dlg: AlertDialog? = null
        fun row(title: String, insert: String, del: () -> Unit) {
            val r = a.label(title, 16f, C.TEXT)
            r.background = a.ripple(C.CARD, 12f)
            r.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10))
            r.setOnClickListener { put(insert); dlg?.dismiss() }
            r.setOnLongClickListener { del(); Engine.save(); dlg?.dismiss(); a.toast("Deleted"); true }
            body.addView(r, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(3), 0, a.dp(3)) })
        }
        body.addView(a.section("VARIABLES"))
        val vs = Engine.ev.vars.keys.sorted()
        if (vs.isEmpty()) body.addView(a.label("none", 14f, C.SUB))
        for (k in vs) row("$k = ${Show.grouped(Engine.ev.vars[k]!!)}", k) { Engine.ev.vars.remove(k) }
        body.addView(a.section("FUNCTIONS"))
        if (Engine.ev.fns.isEmpty()) body.addView(a.label("none", 14f, C.SUB))
        for ((k, f) in Engine.ev.fns.toSortedMap()) row(f.text, "$k(") { Engine.ev.fns.remove(k) }
        dlg = a.sheet("📦 Memory", body)
    }

    private fun helpSheet() {
        val t = """
            • Type naturally: 2πr, 3(x+1), sin 30, 5!, 20%, √2, 2^-3
            • DEG/RAD switches the angle unit. sin(30°) always means degrees.
            • = gives the answer; the next key continues with Ans.
            • S⇔D shows an exact form: 0.75 → 3/4, 1.5708 → π/2, 1.4142 → √2.
            • ENG shows engineering notation (12.5E3 = 12.5 k).

            Easy keys (fill in boxes, no tricky typing):
            • ∫dx  integral, also to ∞
            • d/dx  derivative at a point + its exact formula
            • Σ  sum or Π product, also infinite series
            • lim  limit, also at ∞
            • x=?  solves any equation in x, all real roots

            Typing an equation also works: x^2 - 5x + 6 = 0
            Save values: a = 12   Define functions: f(x) = x^2 + 1
            Long-press ⌫ to clear everything.

            Other tabs: Solve (matrices, systems, statistics, ODEs, formulas), Graph, Convert (with Nepali units and dates) and PSO (a smart optimiser).
        """.trimIndent()
        a.sheet("How to use", a.label(t, 14f, C.TEXT))
    }
}
