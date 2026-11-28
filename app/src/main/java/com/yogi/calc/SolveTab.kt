package com.yogi.calc

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Tools you fill in like a form: calculus, equations, matrices, statistics, ODEs, formulas. */
class SolveTab(private val a: MainActivity) {
    private val ev get() = Engine.ev

    private class Tool(val icon: String, val name: String, val sub: String, val open: () -> Unit)

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Solve", "Fill in the boxes. No tricky typing."))
        val tools = listOf(
            Tool("∫", "Integral", "area, to ∞ too") { integral() },
            Tool("∬", "Double integral", "∫∫ f(x,y) dy dx") { doubleIntegral() },
            Tool("d/dx", "Derivative", "slope + exact formula") { derivative() },
            Tool("lim", "Limit", "left, right, at ∞") { limit() },
            Tool("Σ", "Sum & product", "series, also infinite") { series() },
            Tool("x=?", "Equation", "all real roots") { equation() },
            Tool("xⁿ", "Polynomial", "all roots, complex too") { polynomial() },
            Tool("{ }", "Equation system", "linear & non-linear") { system() },
            Tool("▦", "Matrix", "det, inverse, eigen…") { matrix() },
            Tool("📊", "Statistics", "mean, SD, best-fit curve") { statistics() },
            Tool("〰", "Differential eq.", "dy/dx = f(x, y)") { ode() },
            Tool("≈", "Taylor series", "polynomial approximation") { taylor() },
            Tool("🔢", "Number facts", "primes, factors, lakh/crore") { numberTools() },
            Tool("📐", "Formulas", "solve for any letter") { formulas() }
        )
        var row: LinearLayout? = null
        tools.forEachIndexed { i, t ->
            if (i % 2 == 0) {
                row = a.hbox().also { it.setPadding(a.dp(10), 0, a.dp(10), 0); col.addView(it) }
            }
            val c = a.vbox()
            c.background = a.ripple(C.CARD, 20f)
            c.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14))
            c.addView(a.label(t.icon, 24f, C.ACCENT, true))
            c.addView(a.label(t.name, 16f, C.TEXT, true))
            c.addView(a.label(t.sub, 12f, C.SUB))
            c.setOnClickListener { c.tick(); t.open() }
            row!!.addView(c, LinearLayout.LayoutParams(0, WRAP, 1f).also { it.setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) })
        }
        if (tools.size % 2 == 1) row!!.addView(View(a), LinearLayout.LayoutParams(0, WRAP, 1f))
        return sv
    }

    // ------------------------------------------------------------ page frame

    private fun need(box: LinearLayout, what: String): String {
        val v = box.value
        if (v.isEmpty()) throw CalcError("Fill in $what")
        return v
    }

    private fun num(box: LinearLayout, what: String): Double {
        val v = ev.evalText(need(box, what))
        if (v.isNaN()) throw CalcError("$what is not a number")
        return v
    }

    private fun two(l: View, r: View): View {
        val row = a.hbox()
        row.addView(l, LinearLayout.LayoutParams(0, WRAP, 1f).also { it.setMargins(0, 0, a.dp(6), 0) })
        row.addView(r, LinearLayout.LayoutParams(0, WRAP, 1f))
        return row
    }

    private fun labelled(label: String, v: View): View {
        val b = a.vbox()
        b.addView(a.fieldLabel(label))
        b.addView(v)
        return b
    }

    /** Opens a tool page. [setup] adds fields to the form and returns the work to do on Calculate. */
    private fun tool(title: String, desc: String, keys: Boolean = true, back: () -> Unit = { a.show(1) }, setup: (LinearLayout) -> (() -> List<View>)) {
        val (sv, col) = a.page()
        val head = a.hbox()
        head.setPadding(a.dp(10), a.dp(10), a.dp(10), 0)
        val bk = a.label("←", 24f, C.ACCENT, true)
        bk.setPadding(a.dp(10), a.dp(2), a.dp(14), a.dp(2))
        bk.background = a.ripple(0x00000000, 12f)
        bk.setOnClickListener { back() }
        head.addView(bk)
        head.addView(a.label(title, 24f, C.TEXT, true))
        col.addView(head)
        col.addView(a.note(desc))
        val form = a.vbox()
        form.setPadding(a.dp(16), 0, a.dp(16), 0)
        col.addView(form)
        val work = setup(form)
        if (keys) col.addView(a.mathKeys().lin(t = a.dp(6)))
        val out = a.vbox()
        col.addView(a.pill("Calculate") {
            out.removeAllViews()
            try {
                work().forEach { out.addView(it) }
            } catch (e: CalcError) {
                out.addView(a.errorCard(e.message ?: "Error"))
            } catch (e: StackOverflowError) {
                out.addView(a.errorCard("Too deep (a function calls itself?)"))
            } catch (e: Exception) {
                out.addView(a.errorCard("Can't work that out: ${e.message ?: e.javaClass.simpleName}"))
            }
            sv.post { sv.smoothScrollTo(0, out.top) }
        }.lin(l = a.dp(16), t = a.dp(12), r = a.dp(16), b = a.dp(6)))
        col.addView(out)
        a.openSub(sv) { back() }
    }

    private fun lines(vararg p: Pair<String, String>) = p.toList()

    private fun fmt(v: Double, sig: Int = 12) = Show.num(Calculus.clean(v), sig)

    // ------------------------------------------------------------ calculus

    private fun integral() = tool("∫ Integral", "Area under f(x) from a to b. Use ∞ (or inf) for an endless range. Holes like sin(x)/x at 0 are handled.") { form ->
        val f = a.mathInput("f(x), e.g. exp(-x^2)", Store.str("s_int_f"))
        form.addView(labelled("f(x)", f))
        val lo = a.mathInput("a", Store.str("s_int_a", "0"), preview = false)
        val hi = a.mathInput("b", Store.str("s_int_b", "1"), preview = false)
        form.addView(two(labelled("from a", lo), labelled("to b", hi)))
        val work = {
            Store.setStr("s_int_f", f.value); Store.setStr("s_int_a", lo.value); Store.setStr("s_int_b", hi.value)
            val node = ev.parse(need(f, "f(x)"))
            val aa = num(lo, "a")
            val bb = num(hi, "b")
            val r = ev.withVar("x", node) { g -> Calculus.integrate(g, aa, bb) }
            val rows = ArrayList<Pair<String, String>>()
            rows.add("Error estimate" to "± " + Show.num(r.error, 3))
            rows.add("Function evaluations" to r.evals.toString())
            if (!aa.isInfinite() && !bb.isInfinite() && bb != aa) rows.add("Average value of f" to fmt(r.value / (bb - aa), 10))
            Units.exactForm(r.value)?.let { rows.add("Looks like" to it) }
            listOf(a.answerCard("∫ ${Show.prettyText(f.value)} dx  from ${lo.value} to ${hi.value}", fmt(r.value), rows))
        }
        work
    }

    private fun doubleIntegral() = tool("∬ Double integral", "∫ₐᵇ ∫ c(x)…d(x) f(x, y) dy dx. The inner limits may use x, so you can integrate over circles and triangles.") { form ->
        val f = a.mathInput("f(x, y), e.g. x*y", Store.str("s_di_f"))
        form.addView(labelled("f(x, y)", f))
        val xa = a.mathInput("a", Store.str("s_di_a", "0"), preview = false)
        val xb = a.mathInput("b", Store.str("s_di_b", "1"), preview = false)
        form.addView(two(labelled("x from", xa), labelled("x to", xb)))
        val yc = a.mathInput("c(x)", Store.str("s_di_c", "0"))
        val yd = a.mathInput("d(x)", Store.str("s_di_d", "x"))
        form.addView(two(labelled("y from", yc), labelled("y to", yd)))
        val work = {
            Store.setStr("s_di_f", f.value); Store.setStr("s_di_a", xa.value); Store.setStr("s_di_b", xb.value)
            Store.setStr("s_di_c", yc.value); Store.setStr("s_di_d", yd.value)
            val fn = ev.parse(need(f, "f(x, y)"))
            val cN = ev.parse(need(yc, "y from"))
            val dN = ev.parse(need(yd, "y to"))
            val aa = num(xa, "x from")
            val bb = num(xb, "x to")
            val v = ev.withVar("x", Node.Num(0.0)) { _ ->
                ev.withVar("y", fn) { fy ->
                    Calculus.integrate({ x ->
                        ev.vars["x"] = x
                        val lo = ev.eval(cN)
                        val hi = ev.eval(dN)
                        Calculus.integrate(fy, lo, hi, 1e-9).value
                    }, aa, bb, 1e-8).value
                }
            }
            listOf(a.answerCard("∬ ${Show.prettyText(f.value)} dy dx", fmt(v, 10),
                lines("Region" to "x: ${xa.value} → ${xb.value},  y: ${yc.value} → ${yd.value}")))
        }
        work
    }

    private fun derivative() = tool("d/dx Derivative", "The exact derivative formula, and its value at a point (radians).") { form ->
        val f = a.mathInput("f(x), e.g. x^2*sin(x)", Store.str("s_der_f"))
        form.addView(labelled("f(x)", f))
        val at = a.mathInput("x₀", Store.str("s_der_at", "1"), preview = false)
        form.addView(labelled("at x =", at))
        val work = {
            Store.setStr("s_der_f", f.value); Store.setStr("s_der_at", at.value)
            val node = ev.parse(need(f, "f(x)"))
            val x0 = num(at, "the point")
            val cards = ArrayList<View>()
            val d1: Node? = try { Sym.diff(node, "x") } catch (_: CalcError) { null }
            val d2: Node? = d1?.let { try { Sym.diff(it, "x") } catch (_: CalcError) { null } }
            val fx = ev.withVar("x", node) { g -> g(x0) }
            val slope = d1?.let { d -> ev.withVar("x", d) { g -> g(x0) } }?.takeIf { !it.isNaN() }
                ?: ev.withVar("x", node) { g -> Calculus.derivative(g, x0) }
            val curv = d2?.let { d -> ev.withVar("x", d) { g -> g(x0) } }?.takeIf { !it.isNaN() }
                ?: ev.withVar("x", node) { g -> Calculus.derivative2(g, x0) }
            val rows = ArrayList<Pair<String, String>>()
            rows.add("f(${fmt(x0)})" to fmt(fx))
            rows.add("f″(${fmt(x0)})" to fmt(curv))
            val c0 = fx - slope * x0
            rows.add("Tangent line" to "y = ${fmt(slope, 8)}x ${if (c0 < 0) "−" else "+"} ${fmt(abs(c0), 8)}")
            if (abs(slope) > 1e-12) rows.add("Normal line slope" to fmt(-1 / slope, 8))
            rows.add("Shape here" to when {
                abs(slope) < 1e-9 && curv > 0 -> "minimum point ∪"
                abs(slope) < 1e-9 && curv < 0 -> "maximum point ∩"
                slope > 0 -> "rising ↗"
                else -> "falling ↘"
            })
            cards.add(a.answerCard("f′(${fmt(x0)})", fmt(slope), rows))
            if (d1 != null) {
                val c = a.card(C.CARD2)
                c.addView(a.label("Exact formulas", 13f, C.SUB, true))
                c.addView(a.label("f′(x) = " + Show.pretty(d1), 17f, C.ACCENT2).lin(t = a.dp(6)))
                if (d2 != null) c.addView(a.label("f″(x) = " + Show.pretty(d2), 15f, C.TEXT).lin(t = a.dp(6)))
                c.addView(a.label("Tap to copy f′(x)", 11f, C.SUB).lin(t = a.dp(6)))
                c.setOnClickListener { a.copy(Show.text(d1)) }
                cards.add(c)
            } else cards.add(a.errorCard("No exact formula for this one, the value above is numerical."))
            cards
        }
        work
    }

    private fun limit() = tool("lim Limit", "Where f(x) is heading as x gets close to a. Use ∞ or −∞ for far away.") { form ->
        val f = a.mathInput("f(x), e.g. (1+1/x)^x", Store.str("s_lim_f"))
        form.addView(labelled("f(x)", f))
        val at = a.mathInput("a", Store.str("s_lim_a", "inf"), preview = false)
        form.addView(labelled("x →", at))
        val work = {
            Store.setStr("s_lim_f", f.value); Store.setStr("s_lim_a", at.value)
            val node = ev.parse(need(f, "f(x)"))
            val x0 = num(at, "a")
            ev.withVar("x", node) { g ->
                if (x0.isInfinite()) {
                    val v = Calculus.clean(Calculus.limit(g, x0))
                    val rows = ArrayList<Pair<String, String>>()
                    Units.exactForm(v)?.let { rows.add("Looks like" to it) }
                    listOf(a.answerCard("lim x→${if (x0 > 0) "∞" else "−∞"}", Show.num(v), rows))
                } else {
                    val l = Calculus.clean(Calculus.limit(g, x0, -1))
                    val r = Calculus.clean(Calculus.limit(g, x0, 1))
                    val both = try { Show.num(Calculus.clean(Calculus.limit(g, x0))) } catch (e: CalcError) { "does not exist" }
                    val value = g(x0)
                    val rows = lines(
                        "From the left x→${fmt(x0)}⁻" to Show.num(l, 10),
                        "From the right x→${fmt(x0)}⁺" to Show.num(r, 10),
                        "f(${fmt(x0)}) itself" to (if (value.isNaN()) "undefined" else Show.num(value, 10))
                    ).toMutableList()
                    Units.exactForm(r)?.let { rows.add("Looks like" to it) }
                    listOf(a.answerCard("lim x→${fmt(x0)}", both, rows, if (both == "does not exist") C.RED else C.ACCENT))
                }
            }
        }
        work
    }

    private fun series() = tool("Σ Sum & product", "Adds (or multiplies) f(n) for every whole n from a to b. b can be ∞.") { form ->
        val f = a.mathInput("f(n), e.g. 1/n^2", Store.str("s_ser_f"))
        form.addView(labelled("f(n)", f))
        val lo = a.mathInput("a", Store.str("s_ser_a", "1"), preview = false)
        val hi = a.mathInput("b", Store.str("s_ser_b", "inf"), preview = false)
        form.addView(two(labelled("n from", lo), labelled("to", hi)))
        val work = {
            Store.setStr("s_ser_f", f.value); Store.setStr("s_ser_a", lo.value); Store.setStr("s_ser_b", hi.value)
            val node = ev.parse(need(f, "f(n)"))
            val aa = num(lo, "from")
            val bb = num(hi, "to")
            val (s, p) = ev.withVar("n", node) { g ->
                val s = Calculus.sum(g, aa, bb)
                val p = if (bb.isInfinite()) null else try { Calculus.prod(g, aa, bb) } catch (_: CalcError) { null }
                s to p
            }
            val rows = ArrayList<Pair<String, String>>()
            Units.exactForm(s)?.let { rows.add("Looks like" to it) }
            if (abs(s - Math.PI * Math.PI / 6) < 1e-9) rows.add("Famous!" to "π²/6 (Basel problem)")
            if (p != null) rows.add("Π product instead" to Show.num(p, 10))
            if (!bb.isInfinite()) rows.add("Number of terms" to Show.num(Math.floor(bb) - Math.ceil(aa) + 1))
            listOf(a.answerCard("Σ ${Show.prettyText(f.value)}", Show.num(s), rows))
        }
        work
    }

    // ------------------------------------------------------------ algebra

    private fun equation() = tool("x = ? Equation", "Finds every real solution in the search range. Example: x^3 = 2x + 5, or cos(x) = x.") { form ->
        val eq = a.mathInput("equation in x", Store.str("s_eq", "x^3 - 2x - 5 = 0"))
        form.addView(labelled("Equation", eq))
        val lo = a.mathInput("-100", Store.str("s_eq_lo", "-100"), preview = false)
        val hi = a.mathInput("100", Store.str("s_eq_hi", "100"), preview = false)
        form.addView(two(labelled("search from", lo), labelled("to", hi)))
        val work = {
            Store.setStr("s_eq", eq.value); Store.setStr("s_eq_lo", lo.value); Store.setStr("s_eq_hi", hi.value)
            val text = need(eq, "the equation")
            val h = Algebra.eqNode(if (text.contains('=')) text else "$text = 0", ev)
            val l = num(lo, "from")
            val r = num(hi, "to")
            if (!(r > l)) throw CalcError("'to' must be bigger than 'from'")
            val roots = ev.withVar("x", h) { g -> Calculus.allRoots(g, l, r, 20000) }
            if (roots.isEmpty()) listOf(a.errorCard("No real solution between ${fmt(l)} and ${fmt(r)}. Try a wider range."))
            else {
                val c = a.card(C.CARD2)
                c.addView(a.label("${roots.size} solution${if (roots.size > 1) "s" else ""}", 13f, C.SUB, true))
                for ((i, x) in roots.take(60).withIndex()) {
                    val ex = Units.exactForm(x)?.let { "   ($it)" } ?: ""
                    c.addView(a.label("x${if (roots.size > 1) Show.sub((i + 1).toString()) else ""} = ${Show.num(x)}$ex", 19f, C.ACCENT, true).lin(t = a.dp(4)))
                }
                c.setOnClickListener { a.copy(roots.joinToString(", ") { Show.num(it) }) }
                listOf(c)
            }
        }
        work
    }

    private fun polynomial() = tool("xⁿ Polynomial", "Type the coefficients from the highest power down. 1, -6, 11, -6  means  x³ − 6x² + 11x − 6.") { form ->
        val co = a.mathInput("1, -6, 11, -6", Store.str("s_poly", "1, -6, 11, -6"), preview = false)
        form.addView(labelled("Coefficients", co))
        val work = {
            Store.setStr("s_poly", co.value)
            val c = Algebra.parseList(need(co, "the coefficients"), ev).toList()
            val trimmed = c.dropWhile { it == 0.0 }
            val roots = Algebra.polyRoots(c)
            val card = a.card(C.CARD2)
            card.addView(a.label(Algebra.polyText(trimmed) + " = 0", 17f, C.TEXT, true))
            card.addView(a.label("Roots", 13f, C.SUB, true).lin(t = a.dp(8)))
            roots.forEachIndexed { i, z ->
                card.addView(a.label("x${Show.sub((i + 1).toString())} = ${z.show()}", 19f, if (z.isReal()) C.ACCENT else C.ACCENT2, true).lin(t = a.dp(3)))
            }
            val rows = ArrayList<Pair<String, String>>()
            if (trimmed.size == 3) {
                val (qa, qb, qc) = trimmed
                val disc = qb * qb - 4 * qa * qc
                rows.add("Discriminant b² − 4ac" to fmt(disc))
                rows.add("Vertex" to "(${fmt(-qb / (2 * qa), 8)}, ${fmt(qc - qb * qb / (4 * qa), 8)})")
                rows.add("Opens" to if (qa > 0) "upward ∪" else "downward ∩")
            }
            if (trimmed.size >= 2) {
                rows.add("Sum of roots" to fmt(-trimmed[1] / trimmed[0], 10))
                rows.add("Product of roots" to fmt((if ((trimmed.size - 1) % 2 == 0) 1 else -1) * trimmed.last() / trimmed[0], 10))
            }
            for ((k, v) in rows) card.addView(a.resultRow(k, v))
            listOf<View>(card)
        }
        work
    }

    private fun system() = tool("{ } Equation system", "One equation per line. Any letters are unknowns. Linear systems are solved exactly; others by Newton's method.") { form ->
        val t = a.textArea("2x + y - z = 8\n-3x - y + 2z = -11\n-2x + y + 2z = -3", Store.str("s_sys", "2x + y - z = 8\n-3x - y + 2z = -11\n-2x + y + 2z = -3"), 4)
        t.typeface = android.graphics.Typeface.MONOSPACE
        t.setOnFocusChangeListener { _, has -> if (has) Focus.last = t }
        form.addView(labelled("Equations", t))
        val work = {
            Store.setStr("s_sys", t.text.toString())
            val r = Algebra.solveSystem(t.text.toString().lines(), Engine.ev)
            val c = a.card(C.CARD2)
            c.addView(a.label(r.note, 13f, C.SUB, true))
            r.names.forEachIndexed { i, n -> c.addView(a.label("$n = ${Show.num(r.values[i])}", 21f, C.ACCENT, true).lin(t = a.dp(4))) }
            if (!r.linear) c.addView(a.resultRow("Residual", Show.num(r.residual, 3)))
            c.setOnClickListener { a.copy(r.names.indices.joinToString(", ") { "${r.names[it]} = ${Show.num(r.values[it])}" }) }
            listOf<View>(c)
        }
        work
    }

    private fun matrix() {
        var op = Store.int("s_mat_op", 0)
        val ops = listOf("det A", "A⁻¹", "Aᵀ", "A × B", "A + B", "A − B", "Aⁿ", "rank & RREF", "eigenvalues", "solve A·x = B")
        tool("▦ Matrix", "One row per line, values split by spaces or commas. Values can be formulas (sqrt(2), pi/4).", keys = false) { form ->
            val ma = a.textArea("2 1\n1 3", Store.str("s_mat_a", "2 1\n1 3"), 3)
            ma.typeface = android.graphics.Typeface.MONOSPACE
            form.addView(labelled("Matrix A", ma))
            val mb = a.textArea("1 0\n0 1", Store.str("s_mat_b", "1\n2"), 2)
            mb.typeface = android.graphics.Typeface.MONOSPACE
            form.addView(labelled("Matrix B (for A×B, A±B, A·x = B)", mb))
            val power = a.mathInput("n for Aⁿ", Store.str("s_mat_n", "2"), preview = false)
            form.addView(labelled("n (for Aⁿ)", power))
            val chips = a.vbox()
            fun drawChips() {
                chips.removeAllViews()
                var row = a.hbox()
                ops.forEachIndexed { i, s ->
                    if (i % 4 == 0) { row = a.hbox(); chips.addView(row) }
                    row.addView(a.chip(s, i == op) { op = i; Store.setInt("s_mat_op", i); drawChips() })
                }
            }
            drawChips()
            form.addView(labelled("Operation", chips))
            val work = {
                Store.setStr("s_mat_a", ma.text.toString()); Store.setStr("s_mat_b", mb.text.toString()); Store.setStr("s_mat_n", power.value)
                val A = Algebra.parseMatrix(ma.text.toString(), ev)
                fun B() = Algebra.parseMatrix(mb.text.toString(), ev)
                val card = a.card(C.CARD2)
                card.addView(a.label(ops[op], 13f, C.SUB, true))
                when (op) {
                    0 -> card.addView(a.label("det A = " + fmt(Algebra.det(A)), 24f, C.ACCENT, true))
                    1 -> card.addView(a.mono(Algebra.show(Algebra.inverse(A))))
                    2 -> card.addView(a.mono(Algebra.show(Algebra.transpose(A))))
                    3 -> card.addView(a.mono(Algebra.show(Algebra.mul(A, B()))))
                    4 -> card.addView(a.mono(Algebra.show(Algebra.add(A, B(), 1.0))))
                    5 -> card.addView(a.mono(Algebra.show(Algebra.add(A, B(), -1.0))))
                    6 -> card.addView(a.mono(Algebra.show(Algebra.power(A, num(power, "n").toInt()))))
                    7 -> {
                        val (r, rank) = Algebra.rref(A)
                        card.addView(a.label("Rank = $rank", 22f, C.ACCENT, true))
                        card.addView(a.mono(Algebra.show(r)).lin(t = a.dp(6)))
                    }
                    8 -> {
                        val (cp, ev2) = Algebra.eigen(A)
                        card.addView(a.label("Characteristic polynomial:\n" + Algebra.polyText(cp).replace("x", "λ"), 14f, C.SUB))
                        ev2.forEachIndexed { i, z -> card.addView(a.label("λ${Show.sub((i + 1).toString())} = ${z.show()}", 19f, C.ACCENT, true).lin(t = a.dp(3))) }
                        if (A.size == A[0].size) {
                            var tr = 0.0
                            for (i in A.indices) tr += A[i][i]
                            card.addView(a.resultRow("Trace", fmt(tr)))
                            card.addView(a.resultRow("Determinant", fmt(Algebra.det(A))))
                        }
                    }
                    else -> {
                        val b = B()
                        val x = Algebra.mul(Algebra.inverse(A), b)
                        card.addView(a.label("x =", 15f, C.SUB))
                        card.addView(a.mono(Algebra.show(x)))
                    }
                }
                listOf<View>(card)
            }
            work
        }
    }

    private fun statistics() = tool("📊 Statistics", "Numbers split by spaces, commas or new lines. Add Y values (same count) to get the best-fit curves.", keys = false) { form ->
        val xs = a.textArea("12 15 11 19 22 15", Store.str("s_st_x", "2 4 5 7 9 12"), 3)
        form.addView(labelled("X data", xs))
        val ys = a.textArea("(optional)", Store.str("s_st_y", "3.1 5.2 6.8 9.9 13.4 18.0"), 2)
        form.addView(labelled("Y data (optional, for regression)", ys))
        val work = {
            Store.setStr("s_st_x", xs.text.toString()); Store.setStr("s_st_y", ys.text.toString())
            val x = Algebra.parseList(xs.text.toString(), ev)
            val cards = ArrayList<View>()
            val c = a.card(C.CARD2)
            c.addView(a.label("X summary", 13f, C.SUB, true))
            for ((k, v) in Algebra.describe(x)) c.addView(a.resultRow(k, v))
            cards.add(c)
            val yt = ys.text.toString().trim()
            if (yt.isNotEmpty()) {
                val y = Algebra.parseList(yt, ev)
                val fits = Algebra.fits(x, y)
                val f = a.card(C.CARD2)
                f.addView(a.label("Best-fit curves (best first)", 13f, C.SUB, true))
                f.addView(a.resultRow("Correlation r", fmt(Algebra.correlation(x, y), 6)))
                for (fit in fits) {
                    f.addView(a.label("${fit.name}   R² = ${Show.num(fit.r2, 6)}", 15f, C.ACCENT, true).lin(t = a.dp(8)))
                    f.addView(a.label(fit.formula, 14f, C.TEXT))
                }
                cards.add(f)
            }
            cards
        }
        work
    }

    private fun ode() = tool("〰 Differential equation", "dy/dx = f(x, y) with a starting point. Solved with 4th-order Runge–Kutta.") { form ->
        val f = a.mathInput("f(x, y), e.g. x + y", Store.str("s_ode_f", "y - x^2 + 1"))
        form.addView(labelled("dy/dx =", f))
        val x0 = a.mathInput("x₀", Store.str("s_ode_x0", "0"), preview = false)
        val y0 = a.mathInput("y₀", Store.str("s_ode_y0", "0.5"), preview = false)
        form.addView(two(labelled("start x₀", x0), labelled("start y₀", y0)))
        val x1 = a.mathInput("x end", Store.str("s_ode_x1", "2"), preview = false)
        val st = a.mathInput("steps", Store.str("s_ode_n", "1000"), preview = false)
        form.addView(two(labelled("find y at x =", x1), labelled("steps", st)))
        val work = {
            Store.setStr("s_ode_f", f.value); Store.setStr("s_ode_x0", x0.value); Store.setStr("s_ode_y0", y0.value)
            Store.setStr("s_ode_x1", x1.value); Store.setStr("s_ode_n", st.value)
            val node = ev.parse(need(f, "f(x, y)"))
            val xa = num(x0, "x₀")
            val ya = num(y0, "y₀")
            val xb = num(x1, "x end")
            val n = num(st, "steps").toInt().coerceIn(1, 200_000)
            val pts = ev.withVar("x", Node.Num(0.0)) { _ ->
                ev.withVar("y", Node.Num(0.0)) { _ ->
                    Calculus.rk4({ x, y -> ev.vars["x"] = x; ev.vars["y"] = y; ev.eval(node) }, xa, ya, xb, n)
                }
            }
            val card = a.answerCard("y(${fmt(xb)})", Show.num(pts.last().second, 10))
            val table = StringBuilder("      x            y\n")
            val stepShow = max(1, pts.size / 10)
            for (i in pts.indices step stepShow) table.append(String.format(java.util.Locale.US, "%10.4f   %14.8g\n", pts[i].first, pts[i].second))
            if ((pts.size - 1) % stepShow != 0) table.append(String.format(java.util.Locale.US, "%10.4f   %14.8g\n", pts.last().first, pts.last().second))
            val t = a.card(C.CARD2)
            t.addView(a.label("Table", 13f, C.SUB, true))
            t.addView(a.mono(table.toString(), 13f))
            listOf(card, t)
        }
        work
    }

    private fun taylor() = tool("≈ Taylor series", "A polynomial that copies f(x) near a point. Great for estimates by hand.") { form ->
        val f = a.mathInput("f(x), e.g. exp(x)", Store.str("s_tay_f", "cos(x)"))
        form.addView(labelled("f(x)", f))
        val at = a.mathInput("a", Store.str("s_tay_a", "0"), preview = false)
        val ord = a.mathInput("order", Store.str("s_tay_n", "6"), preview = false)
        form.addView(two(labelled("around x =", at), labelled("up to power", ord)))
        val work = {
            Store.setStr("s_tay_f", f.value); Store.setStr("s_tay_a", at.value); Store.setStr("s_tay_n", ord.value)
            val node = ev.parse(need(f, "f(x)"))
            val x0 = num(at, "a")
            val n = num(ord, "order").toInt().coerceIn(1, 10)
            val (coefs, text) = Sym.taylor(ev, node, "x", x0, n)
            val rows = ArrayList<Pair<String, String>>()
            val test = x0 + 0.1
            val approx = coefs.withIndex().sumOf { (k, c) -> c * Math.pow(test - x0, k.toDouble()) }
            val exact = ev.withVar("x", node) { g -> g(test) }
            rows.add("Check at x = ${fmt(test)}" to "${Show.num(approx, 10)} vs ${Show.num(exact, 10)}")
            val c = a.answerCard("f(x) ≈", text, rows, C.ACCENT2)
            listOf(c)
        }
        work
    }

    // ------------------------------------------------------------ numbers

    private fun numberTools() = tool("🔢 Number facts", "Prime factors, divisors, Roman numerals, and the number in lakh/crore words.", keys = false) { form ->
        val n = a.mathInput("a whole number", Store.str("s_num", "360"), preview = false)
        form.addView(labelled("Number", n))
        val work = {
            Store.setStr("s_num", n.value)
            val v = num(n, "the number")
            if (v != Math.floor(v) || abs(v) > 9e15) throw CalcError("Use a whole number up to 9×10¹⁵")
            val x = abs(v).toLong()
            val rows = ArrayList<Pair<String, String>>()
            val fac = factor(x)
            rows.add("Prime?" to if (x > 1 && fac.size == 1 && fac.values.first() == 1) "Yes, it's prime" else "No")
            if (x > 1) rows.add("Prime factors" to fac.entries.joinToString(" × ") { (p, e) -> if (e == 1) "$p" else "$p${Show.sup(e.toString())}" })
            var count = 1L
            var sum = 1.0
            for ((p, e) in fac) {
                count *= (e + 1)
                var s = 0.0
                var pw = 1.0
                repeat(e + 1) { s += pw; pw *= p }
                sum *= s
            }
            if (x > 0) {
                rows.add("Number of divisors" to count.toString())
                rows.add("Sum of divisors" to Show.num(sum))
                if (count <= 64) rows.add("Divisors" to divisors(fac).joinToString(", "))
                rows.add("Perfect number?" to if (sum - x == x.toDouble()) "Yes" else "No")
            }
            rows.add("Even / odd" to if (x % 2 == 0L) "even" else "odd")
            rows.add("Binary" to java.lang.Long.toBinaryString(x))
            rows.add("Hexadecimal" to java.lang.Long.toHexString(x).uppercase())
            if (x in 1L..3999L) rows.add("Roman" to roman(x.toInt()))
            rows.add("√ (square root)" to Show.num(sqrt(x.toDouble()), 10))
            rows.add("Nepali/Indian grouping" to indianGroup(x))
            val words = lakhWords(x)
            listOf(a.answerCard((if (v < 0) "−" else "") + indianGroup(x), words, rows, C.ACCENT2))
        }
        work
    }

    private fun factor(n0: Long): LinkedHashMap<Long, Int> {
        val out = LinkedHashMap<Long, Int>()
        var n = n0
        if (n < 2) return out
        var p = 2L
        while (p * p <= n) {
            while (n % p == 0L) { out[p] = (out[p] ?: 0) + 1; n /= p }
            p += if (p == 2L) 1 else 2
        }
        if (n > 1) out[n] = (out[n] ?: 0) + 1
        return out
    }

    private fun divisors(f: Map<Long, Int>): List<Long> {
        var ds = listOf(1L)
        for ((p, e) in f) {
            val next = ArrayList<Long>()
            for (d in ds) {
                var m = d
                repeat(e + 1) { next.add(m); m *= p }
            }
            ds = next
        }
        return ds.sorted()
    }

    private fun roman(n0: Int): String {
        val vals = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val syms = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        var n = n0
        val sb = StringBuilder()
        for (i in vals.indices) while (n >= vals[i]) { sb.append(syms[i]); n -= vals[i] }
        return sb.toString()
    }

    /** 12,34,56,789 */
    private fun indianGroup(x: Long): String {
        val s = x.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }

    /** 12 crore 34 lakh 56 thousand 789 */
    private fun lakhWords(x: Long): String {
        if (x == 0L) return "zero"
        val units = listOf(1_00_00_00_00_000L to "kharab", 1_00_00_00_000L to "arab", 1_00_00_000L to "crore", 1_00_000L to "lakh", 1000L to "thousand", 100L to "hundred")
        var n = x
        val parts = ArrayList<String>()
        for ((size, name) in units) {
            if (n >= size) {
                val q = n / size
                parts.add("${if (q >= 1000) indianGroup(q) else q.toString()} $name")
                n %= size
            }
        }
        if (n > 0) parts.add(n.toString())
        return parts.joinToString(" ")
    }

    // ------------------------------------------------------------ formulas

    private fun formulas() {
        val (sv, col) = a.page()
        val head = a.hbox()
        head.setPadding(a.dp(10), a.dp(10), a.dp(10), 0)
        val bk = a.label("←", 24f, C.ACCENT, true)
        bk.setPadding(a.dp(10), a.dp(2), a.dp(14), a.dp(2))
        bk.setOnClickListener { a.show(1) }
        head.addView(bk)
        head.addView(a.label("📐 Formulas", 24f, C.TEXT, true))
        col.addView(head)
        col.addView(a.note("Pick a formula, fill in what you know and leave one box empty: that one is solved for. Works for any letter, not just the first."))

        val own = a.card(0x3333DDD9)
        own.addView(a.label("✏️  Your own formula", 17f, C.TEXT, true))
        own.addView(a.label("Type any equation (like  v = s/t  or  A = P(1+r)^n) and solve it for any letter", 13f, C.SUB))
        own.setOnClickListener { custom() }
        col.addView(own)
        val mine = Store.list("my_formulas")
        for (m in mine) {
            val c = a.card()
            c.addView(a.label("⭐ $m", 15f, C.TEXT, true))
            c.setOnClickListener { solveFormula(Formula("Mine", "⭐", m, m, autoVars(m).map { it to it }), back = { formulas() }) }
            c.setOnLongClickListener {
                Store.setList("my_formulas", mine.filter { it != m }); a.toast("Removed"); formulas(); true
            }
            col.addView(c)
        }
        var group = ""
        for (f in Formulas.ALL) {
            if (f.group != group) { group = f.group; col.addView(a.section(group.uppercase())) }
            val c = a.card()
            val row = a.hbox()
            row.addView(a.label(f.icon, 22f).lin(WRAP, WRAP, r = a.dp(12)))
            val txt = a.vbox()
            txt.addView(a.label(f.title, 16f, C.TEXT, true))
            txt.addView(a.label(Show.prettyText(f.equation.substringBefore('=')) + " = " + Show.prettyText(f.equation.substringAfter('='), f.vars.map { it.first }.toSet()), 13f, C.ACCENT2))
            row.addView(txt.lin(0, WRAP, 1f))
            c.addView(row)
            c.setOnClickListener { c.tick(); solveFormula(f, back = { formulas() }) }
            col.addView(c)
        }
        a.openSub(sv) { a.show(1) }
    }

    /** Letters in an equation (whole words count as one name). */
    private fun autoVars(eq: String): List<String> =
        Regex("[A-Za-z_][A-Za-z0-9_]*").findAll(eq).map { it.value }
            .filter { it !in Names.FUNCS && it !in Names.CONSTS }.distinct().toList()

    private fun custom() {
        tool("✏️ Your own formula", "Type an equation with one = sign. Every word becomes a box.", back = { formulas() }) { form ->
            val eq = a.mathInput("e.g. P = V^2/R", Store.str("s_custom", "A = P*(1 + r/100)^n"))
            form.addView(labelled("Equation", eq))
            val work = {
                val s = need(eq, "the equation")
                if (s.count { it == '=' } != 1) throw CalcError("Use exactly one =")
                Store.setStr("s_custom", s)
                val vars = autoVars(s)
                if (vars.isEmpty()) throw CalcError("No letters found")
                val mine = Store.list("my_formulas")
                if (s !in mine) { mine.add(0, s); Store.setList("my_formulas", mine.take(30)) }
                a.handler.post { solveFormula(Formula("Mine", "⭐", s, s, vars.map { it to it }), back = { formulas() }) }
                emptyList<View>()
            }
            work
        }
    }

    private fun solveFormula(f: Formula, back: () -> Unit) {
        val names = f.vars.map { it.first }
        tool("${f.icon} ${f.title}", "Fill in every box except the one you want. Leave exactly one empty.", back = back) { form ->
            val eqText = Show.prettyText(f.equation.substringBefore('='), names.toSet()) + " = " +
                Show.prettyText(f.equation.substringAfter('='), names.toSet())
            form.addView(a.label(eqText, 20f, C.ACCENT, true).lin(t = a.dp(4), b = a.dp(6)))
            val boxes = LinkedHashMap<String, LinearLayout>()
            for ((v, what) in f.vars) {
                val box = a.mathInput(v, Store.str("fv_${f.title}_$v"), preview = false)
                form.addView(labelled("$v  —  $what", box))
                boxes[v] = box
            }
            val clear = a.label("Clear all boxes", 13f, C.ACCENT2, true)
            clear.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(4))
            clear.setOnClickListener { boxes.values.forEach { it.edit.setText("") } }
            form.addView(clear)
            val work = {
                val empty = boxes.filter { it.value.value.isEmpty() }.keys.toList()
                if (empty.size != 1) throw CalcError(if (empty.isEmpty()) "Leave one box empty: the one to find" else "Leave only ONE box empty (now: ${empty.joinToString(", ")})")
                val unknown = empty[0]
                val known = HashMap<String, Double>()
                for ((v, b) in boxes) if (v != unknown) {
                    Store.setStr("fv_${f.title}_$v", b.value)
                    known[v] = num(b, v)
                }
                Store.setStr("fv_${f.title}_$unknown", "")
                val (l, r) = f.equation.split("=")
                val nameSet = names.toSet()
                val h = Node.Bin('-', Parser.parse(l, nameSet, ev.fns.keys), Parser.parse(r, nameSet, ev.fns.keys))
                val saved = known.keys.associateWith { ev.vars[it] }
                for ((k, v) in known) ev.vars[k] = v
                val roots = try {
                    ev.withVar(unknown, h) { g ->
                        val found = ArrayList<Double>()
                        for (guess in doubleArrayOf(1.0, 10.0, 0.1, 100.0, 1000.0, 0.01, 1e4, 1e5, 1e6, -1.0, -10.0, -100.0)) {
                            try {
                                val x = Calculus.solveNear(g, guess)
                                if (!x.isNaN() && found.none { abs(it - x) < 1e-9 * max(1.0, abs(x)) }) found.add(x)
                            } catch (_: CalcError) {}
                        }
                        found
                    }
                } finally {
                    for ((k, v) in saved) {
                        if (v == null) ev.vars.remove(k) else ev.vars[k] = v
                    }
                }
                if (roots.isEmpty()) throw CalcError("No answer found for $unknown with these values")
                val best = roots.firstOrNull { it > 0 } ?: roots[0]
                boxes[unknown]?.edit?.setText(Show.num(best, 10))
                val what = f.vars.first { it.first == unknown }.second
                val rows = ArrayList<Pair<String, String>>()
                rows.add("Means" to what)
                val others = roots.filter { it != best }
                if (others.isNotEmpty()) rows.add("Other solutions" to others.sorted().joinToString(", ") { Show.num(it, 8) })
                listOf(a.answerCard("$unknown =", Show.grouped(Calculus.clean(best)), rows))
            }
            work
        }
    }

    @Suppress("unused")
    private fun spacer(): View = View(a).also { it.layoutParams = LinearLayout.LayoutParams(MATCH, a.dp(12)) }

    @Suppress("unused")
    private fun centre(v: View): View = a.hbox().also { it.gravity = Gravity.CENTER; it.addView(v) }

    @Suppress("unused")
    private fun scroll(sv: ScrollView) = sv
}
