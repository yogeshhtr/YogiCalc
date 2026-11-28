package com.yogi.calc

import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.math.BigInteger

/** Unit converter (with Nepali units), number bases and Nepali ↔ English dates. */
class ConvertTab(private val a: MainActivity) {
    private val specials = listOf("📅" to "BS ↔ AD date", "🔢" to "Number base")

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Convert", "Units, Nepali land & gold, bases, dates"))
        val cat = Store.int("cv_cat", 0)
        val names = Units.ALL.map { "${it.icon} ${it.name}" } + specials.map { "${it.first} ${it.second}" }
        val chips = a.hbox()
        chips.setPadding(a.dp(14), 0, a.dp(14), 0)
        names.forEachIndexed { i, n ->
            chips.addView(a.chip(n, i == cat) {
                Store.setInt("cv_cat", i)
                a.show(3)
            })
        }
        val hs = a.hscroll(chips)
        col.addView(hs)
        hs.post { chips.getChildAt(cat)?.let { hs.scrollTo((it.left - a.dp(40)).coerceAtLeast(0), 0) } }
        when {
            cat < Units.ALL.size -> unitPage(col, Units.ALL[cat], cat)
            cat == Units.ALL.size -> datePage(col)
            else -> basePage(col)
        }
        return sv
    }

    private fun unitPage(col: LinearLayout, c: Category, ci: Int) {
        val card = a.card(C.CARD2)
        var from = Store.int("cv_from_$ci", 0).coerceIn(0, c.units.size - 1)
        var to = Store.int("cv_to_$ci", if (c.units.size > 1) 1 else 0).coerceIn(0, c.units.size - 1)
        val value = a.input("Value", true, Store.str("cv_val_$ci", "1"))
        value.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f)
        card.addView(a.fieldLabel("Value (a sum works too: 5+3/4)"))
        card.addView(value)
        val names = c.units.map { "${it.name}  (${it.sym})" }
        val listBox = a.vbox()
        val big = a.label("", 28f, C.ACCENT, true)
        val fromPicker = a.picker(names, from) { from = it; Store.setInt("cv_from_$ci", it); update(c, value, from, to, big, listBox) }
        val toPicker = a.picker(names, to) { to = it; Store.setInt("cv_to_$ci", it); update(c, value, from, to, big, listBox) }
        card.addView(a.fieldLabel("From"))
        card.addView(fromPicker)
        val swap = a.label("⇅  swap", 14f, C.ACCENT2, true)
        swap.setPadding(a.dp(4), a.dp(8), a.dp(4), a.dp(4))
        swap.setOnClickListener {
            Store.setInt("cv_from_$ci", to); Store.setInt("cv_to_$ci", from)
            a.show(3)
        }
        card.addView(swap)
        card.addView(a.fieldLabel("To"))
        card.addView(toPicker)
        card.addView(big.lin(t = a.dp(10)))
        big.setOnClickListener { a.copy(big.text.toString()) }
        col.addView(card)
        if (c.note.isNotEmpty()) col.addView(a.note("ℹ️ " + c.note))
        col.addView(a.section("IN EVERY UNIT"))
        col.addView(listBox)
        value.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, cn: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, cn: Int) {}
            override fun afterTextChanged(s: Editable?) {
                Store.setStr("cv_val_$ci", s?.toString() ?: "")
                update(c, value, from, to, big, listBox)
            }
        })
        update(c, value, from, to, big, listBox)
    }

    private fun update(c: Category, value: EditText, from: Int, to: Int, big: TextView, list: LinearLayout) {
        list.removeAllViews()
        val v = try { Engine.ev.evalText(value.text.toString()) } catch (_: Exception) { Double.NaN }
        if (v.isNaN()) { big.text = "—"; return }
        val f = c.units[from]
        val r = Units.convert(v, f, c.units[to])
        big.text = "${Show.grouped(r)} ${c.units[to].sym}"
        val card = a.card()
        for (u in c.units) {
            val x = Units.convert(v, f, u)
            val row = a.resultRow(u.name, "${Show.num(x, 8)} ${u.sym}", if (u === c.units[to]) C.ACCENT else C.TEXT)
            row.setOnClickListener { a.copy(Show.num(x, 12)) }
            card.addView(row)
        }
        // Nepali land: also say it the traditional way (2 ropani 5 aana 1 paisa 3 daam)
        if (c.name == "Area") {
            val m2 = f.toBase(v)
            card.addView(a.resultRow("Hill style", ropaniText(m2), C.ACCENT2))
            card.addView(a.resultRow("Terai style", bighaText(m2), C.ACCENT2))
        }
        if (c.name == "Weight") {
            val g = f.toBase(v) * 1000
            val tola = g / 11.66375
            val t = Math.floor(tola + 1e-9)
            card.addView(a.resultRow("Gold style", "${Show.num(t)} tola ${Show.num(Calculus.clean((tola - t) * 100), 4)} lal", C.ACCENT2))
        }
        list.addView(card)
    }

    private fun ropaniText(m2: Double): String {
        var daam = m2 / (21.390625 * 0.09290304)
        val r = Math.floor(daam / 256 + 1e-9); daam -= r * 256
        val an = Math.floor(daam / 16 + 1e-9); daam -= an * 16
        val p = Math.floor(daam / 4 + 1e-9); daam -= p * 4
        return "${Show.num(r)}-${Show.num(an)}-${Show.num(p)}-${Show.num(daam, 3)}  (R-A-P-D)"
    }

    private fun bighaText(m2: Double): String {
        var dhur = m2 / (182.25 * 0.09290304)
        val b = Math.floor(dhur / 400 + 1e-9); dhur -= b * 400
        val k = Math.floor(dhur / 20 + 1e-9); dhur -= k * 20
        return "${Show.num(b)}-${Show.num(k)}-${Show.num(dhur, 3)}  (B-K-D)"
    }

    // ------------------------------------------------------------ dates

    private fun datePage(col: LinearLayout) {
        val today = Bs.fromEpoch(Bs.todayEpoch())
        val ad = Bs.adFromEpoch(Bs.todayEpoch())
        val c1 = a.card(C.CARD2)
        c1.addView(a.label("BS → AD  (Nepali date to English)", 13f, C.SUB, true))
        val by = a.input("Year (e.g. 2081)", true, Store.str("cv_by", today?.y?.toString() ?: "2082"))
        val bm = a.input("Month 1–12", true, Store.str("cv_bm", today?.m?.toString() ?: "1"))
        val bd = a.input("Day", true, Store.str("cv_bd", today?.d?.toString() ?: "1"))
        c1.addView(row3(by, bm, bd))
        val out1 = a.label("", 20f, C.ACCENT, true)
        c1.addView(out1)
        col.addView(c1)

        val c2 = a.card(C.CARD2)
        c2.addView(a.label("AD → BS  (English date to Nepali)", 13f, C.SUB, true))
        val ay = a.input("Year", true, Store.str("cv_ay", ad.y.toString()))
        val am = a.input("Month 1–12", true, Store.str("cv_am", ad.m.toString()))
        val adD = a.input("Day", true, Store.str("cv_ad", ad.d.toString()))
        c2.addView(row3(ay, am, adD))
        val out2 = a.label("", 20f, C.ACCENT, true)
        c2.addView(out2)
        col.addView(c2)

        val c3 = a.card(C.CARD2)
        c3.addView(a.label("Days between the two dates above", 13f, C.SUB, true))
        val out3 = a.label("", 17f, C.ACCENT2, true)
        c3.addView(out3)
        col.addView(c3)
        col.addView(a.note("Works for BS ${Bs.FIRST}–${Bs.LAST} (AD 1918–2044). Also shows the weekday and your age."))

        fun upd() {
            Store.setStr("cv_by", by.text.toString()); Store.setStr("cv_bm", bm.text.toString()); Store.setStr("cv_bd", bd.text.toString())
            Store.setStr("cv_ay", ay.text.toString()); Store.setStr("cv_am", am.text.toString()); Store.setStr("cv_ad", adD.text.toString())
            var e1: Long? = null
            var e2: Long? = null
            out1.text = try {
                val y = by.text.toString().trim().toInt()
                val m = bm.text.toString().trim().toInt()
                val d = bd.text.toString().trim().toInt()
                if (!Bs.valid(y) || m !in 1..12 || d !in 1..Bs.daysIn(y, m)) throw CalcError("BS date out of range")
                val e = Bs.toEpoch(BsDate(y, m, d))
                e1 = e
                val r = Bs.adFromEpoch(e)
                "${r.d} ${Bs.AD_MONTHS[r.m - 1]} ${r.y}, ${Bs.DAYS_EN[Bs.weekday(e)]}\n${Bs.MONTHS_NP[m - 1]} ${Bs.MONTHS_EN[m - 1]} has ${Bs.daysIn(y, m)} days"
            } catch (_: Exception) { "—" }
            out2.text = try {
                val y = ay.text.toString().trim().toInt()
                val m = am.text.toString().trim().toInt()
                val d = adD.text.toString().trim().toInt()
                if (m !in 1..12 || d !in 1..Bs.adDaysIn(y, m)) throw CalcError("bad date")
                val e = Bs.epochDay(y, m, d)
                e2 = e
                val b = Bs.fromEpoch(e) ?: throw CalcError("out of range")
                "${b.d} ${Bs.MONTHS_NP[b.m - 1]} (${Bs.MONTHS_EN[b.m - 1]}) ${b.y}, ${Bs.DAYS_NP[Bs.weekday(e)]}"
            } catch (_: Exception) { "—" }
            val x1 = e1
            val x2 = e2
            out3.text = if (x1 != null && x2 != null) {
                val days = kotlin.math.abs(x2 - x1)
                val yrs = days / 365.2425
                "${days} days  ·  ${Show.num(days / 7.0, 5)} weeks  ·  ${Show.num(yrs, 5)} years"
            } else "—"
        }
        for (e in listOf(by, bm, bd, ay, am, adD)) e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, cn: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, cn: Int) {}
            override fun afterTextChanged(s: Editable?) = upd()
        })
        upd()
    }

    private fun row3(x: View, y: View, z: View): View {
        val r = a.hbox()
        r.addView(x, LinearLayout.LayoutParams(0, WRAP, 1.3f).also { it.setMargins(0, 0, a.dp(6), 0) })
        r.addView(y, LinearLayout.LayoutParams(0, WRAP, 1f).also { it.setMargins(0, 0, a.dp(6), 0) })
        r.addView(z, LinearLayout.LayoutParams(0, WRAP, 1f))
        return r
    }

    // ------------------------------------------------------------ number bases

    private fun basePage(col: LinearLayout) {
        val bases = listOf(2 to "Binary (2)", 8 to "Octal (8)", 10 to "Decimal (10)", 16 to "Hex (16)", 36 to "Base 36")
        var from = Store.int("cv_base", 2).coerceIn(0, bases.size - 1)
        val card = a.card(C.CARD2)
        val v = a.input("Number", false, Store.str("cv_bval", "255"))
        v.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        card.addView(a.fieldLabel("Number"))
        card.addView(v)
        val out = a.vbox()
        card.addView(a.fieldLabel("Written in"))
        card.addView(a.picker(bases.map { it.second }, from) {
            from = it
            Store.setInt("cv_base", it)
            show(v.text.toString(), bases[from].first, bases, out)
        })
        card.addView(out)
        col.addView(card)
        col.addView(a.note("Whole numbers of any size. Tap a result to copy it."))
        v.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, cn: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, cn: Int) {}
            override fun afterTextChanged(s: Editable?) {
                Store.setStr("cv_bval", s?.toString() ?: "")
                show(s?.toString() ?: "", bases[from].first, bases, out)
            }
        })
        show(v.text.toString(), bases[from].first, bases, out)
    }

    private fun show(text: String, base: Int, bases: List<Pair<Int, String>>, out: LinearLayout) {
        out.removeAllViews()
        val n: BigInteger = try { Units.parseBase(text, base) } catch (e: CalcError) {
            out.addView(a.label("⚠ ${e.message}", 14f, C.RED))
            return
        }
        for ((b, name) in bases) {
            val s = Units.showBase(n, b)
            val r = a.resultRow(name, s, if (b == base) C.ACCENT else C.TEXT)
            r.setOnClickListener { a.copy(n.toString(b).uppercase()) }
            out.addView(r)
        }
        out.addView(a.resultRow("Bits needed", n.abs().bitLength().toString()))
        if (n.signum() >= 0 && n.bitLength() <= 32) {
            val x = n.toLong()
            out.addView(a.resultRow("As text (if a character)", if (x in 32L..0x10FFFFL) String(Character.toChars(x.toInt())) else "—"))
        }
    }
}
