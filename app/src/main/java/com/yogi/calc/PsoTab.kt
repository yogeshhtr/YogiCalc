package com.yogi.calc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Line chart of the best value found at each step (log scale). */
@SuppressLint("ViewConstructor")
class ChartView(ctx: Context, private val data: DoubleArray) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.ACCENT; style = Paint.Style.STROKE; strokeWidth = 2.2f * d }
    private val grid = Paint().apply { color = 0x22FFFFFF }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; textSize = 10 * d }

    override fun onDraw(c: Canvas) {
        if (data.isEmpty() || width == 0) return
        val last = data.last()
        // distance above the final best, on a log scale, shows the progress best
        val ys = DoubleArray(data.size) { log10(abs(data[it] - last) + 1e-16 * max(1.0, abs(last)) + 1e-300) }
        val lo = ys.minOrNull() ?: 0.0
        val hi = ys.maxOrNull() ?: 1.0
        val span = if (hi - lo < 1e-9) 1.0 else hi - lo
        for (k in 0..4) {
            val y = height * k / 4f
            c.drawLine(0f, y, width.toFloat(), y, grid)
        }
        val p = Path()
        for (i in data.indices) {
            val x = i.toFloat() / max(1, data.size - 1) * width
            val y = ((hi - ys[i]) / span * (height - 16 * d) + 8 * d).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        c.drawPath(p, line)
        c.drawText("gap to final best (log) ↓ over ${data.size} steps", 6 * d, height - 4 * d, txt)
    }
}

/** The PSO tab: a mutated particle-swarm optimiser for hard problems. */
class PsoTab(private val a: MainActivity) {

    private class Preset(val mode: Int, val name: String, val main: String, val ranges: String, val extra: String = "", val maximize: Boolean = false)

    private val presets = listOf(
        Preset(0, "Penstock: cheapest diameter D (m)",
            "2.5E6*D^1.5 + 8*5256*9.81*5*0.9*0.012*1000/D*(4*5/(pi*D^2))^2/(2*9.81)", "D  0.3  5"),
        Preset(0, "Biggest open box from a 30×20 sheet (cut c)", "(30 - 2c)(20 - 2c)c", "c  0  10", maximize = true),
        Preset(0, "Smallest x² + y² with x + y ≥ 4", "x^2 + y^2", "x  -10  10\ny  -10  10", "x + y >= 4"),
        Preset(0, "Fence: most area with 100 m of fence", "L*W", "L  0  100\nW  0  100", "2L + 2W = 100", maximize = true),
        Preset(0, "Rastrigin test (hundreds of traps)", "20 + x^2 - 10cos(2pi x) + y^2 - 10cos(2pi y)", "x  -5.12  5.12\ny  -5.12  5.12"),
        Preset(0, "Rosenbrock banana valley", "(1 - x)^2 + 100(y - x^2)^2", "x  -2  2\ny  -1  3"),
        Preset(1, "Circle meets parabola", "x^2 + y^2 = 25\ny = x^2 - 5", "x  -10  10\ny  -10  10"),
        Preset(1, "Three unknowns, non-linear", "x + y + z = 6\nx*y*z = 6\nx^2 + y^2 + z^2 = 14", "x  -10  10\ny  -10  10\nz  -10  10"),
        Preset(1, "Pipe flow: friction factor (Colebrook)", "1/sqrt(f) = -2*log(0.0001/3.7 + 2.51/(100000*sqrt(f)))", "f  0.001  0.1"),
        Preset(2, "Rating curve Q = a(h − h0)^b", "a*(x - h0)^b", "a  0  100\nh0  0  0.49\nb  0.5  3",
            "0.5 0.91\n1.0 6.78\n1.5 16.1\n2.0 28.0\n2.5 42.3\n3.0 58.8"),
        Preset(2, "Exponential decay y = a·e^(−bx) + c", "a*exp(-b*x) + c", "a  0  20\nb  0  5\nc  -10  10",
            "0 6.02\n1 4.05\n2 2.86\n3 2.10\n4 1.68\n5 1.41\n6 1.25\n8 1.09"),
        Preset(2, "Sine wave y = a·sin(bx + c)", "a*sin(b*x + c)", "a  0  10\nb  0  5\nc  -3.2  3.2",
            "0 1.44\n0.5 2.69\n1 2.99\n1.5 2.24\n2 0.69\n2.5 -1.05\n3 -2.43\n3.5 -2.97\n4 -2.49")
    )

    private val modes = listOf("🎯 Optimise", "🧩 Solve equations", "📈 Fit a curve")

    @Volatile private var cancel = false
    private var running = false

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("PSO", "Mutated particle-swarm optimiser"))
        val mode = Store.int("pso_mode", 0).coerceIn(0, 2)

        val chips = a.hbox()
        chips.setPadding(a.dp(14), 0, a.dp(14), 0)
        modes.forEachIndexed { i, s -> chips.addView(a.chip(s, i == mode) { Store.setInt("pso_mode", i); a.show(4) }) }
        col.addView(a.hscroll(chips))
        col.addView(a.note(when (mode) {
            0 -> "Finds the lowest (or highest) value of any formula, even with hundreds of local traps, kinks or no derivative. Add conditions like x + y <= 10."
            1 -> "Solves systems that Newton's method can't start: any number of unknowns, one equation per line. 'Find all' runs the swarm several times."
            else -> "Fits ANY model to your data (not only straight lines): letters other than x are the parameters to find."
        }))

        val form = a.card(C.CARD2)
        val mine = presets.filter { it.mode == mode }
        form.addView(a.fieldLabel("Example"))
        val main: EditText
        val ranges: EditText
        val extra: EditText
        main = a.textArea(when (mode) { 0 -> "formula to optimise"; 1 -> "one equation per line"; else -> "model in x, e.g. a*x^b" },
            Store.str("pso_main_$mode", mine[0].main), if (mode == 1) 3 else 1)
        ranges = a.textArea("name  low  high (one per line)", Store.str("pso_rng_$mode", mine[0].ranges), 2)
        extra = a.textArea(if (mode == 2) "x y (one pair per line)" else "conditions, e.g. x + y <= 10 (optional)",
            Store.str("pso_extra_$mode", mine[0].extra), if (mode == 2) 4 else 1)
        for (e in listOf(main, ranges, extra)) {
            e.typeface = android.graphics.Typeface.MONOSPACE
            e.setOnFocusChangeListener { _, has -> if (has) Focus.last = e }
        }
        var maximize = Store.bool("pso_max", mine[0].maximize)
        val maxRow = a.hbox()
        fun drawMax() {
            maxRow.removeAllViews()
            maxRow.addView(a.chip("Minimise", !maximize) { maximize = false; Store.setBool("pso_max", false); drawMax() })
            maxRow.addView(a.chip("Maximise", maximize) { maximize = true; Store.setBool("pso_max", true); drawMax() })
        }
        drawMax()
        form.addView(a.picker(listOf("— pick an example —") + mine.map { it.name }, 0) { i ->
            if (i == 0) return@picker
            val p = mine[i - 1]
            main.setText(p.main)
            ranges.setText(p.ranges)
            extra.setText(p.extra)
            maximize = p.maximize
            Store.setBool("pso_max", maximize)
            drawMax()
        })
        form.addView(a.fieldLabel(when (mode) { 0 -> "Formula"; 1 -> "Equations"; else -> "Model y ="}))
        form.addView(main)
        if (mode == 0) form.addView(maxRow)
        form.addView(a.fieldLabel(if (mode == 2) "Parameter ranges (leave empty: automatic)" else "Search ranges (leave empty: −10 … 10)"))
        form.addView(ranges)
        form.addView(a.fieldLabel(if (mode == 2) "Data" else "Conditions (optional)"))
        form.addView(extra)
        col.addView(form)
        col.addView(a.mathKeys())

        // settings
        val set = a.card()
        set.addView(a.label("Swarm settings", 13f, C.SUB, true))
        val np = a.input("particles", true, Store.str("pso_np", "40"))
        val steps = a.input("steps", true, Store.str("pso_it", "400"))
        val mu = a.input("mutation %", true, Store.str("pso_mu", "10"))
        val r = a.hbox()
        for ((lab, e) in listOf("Particles" to np, "Steps" to steps, "Mutation %" to mu)) {
            val b = a.vbox()
            b.addView(a.label(lab, 12f, C.SUB))
            b.addView(e)
            r.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).also { it2 -> it2.setMargins(0, 0, a.dp(6), 0) })
        }
        set.addView(r)
        var findAll = Store.bool("pso_all", true)
        if (mode == 1) {
            val fr = a.hbox()
            fun drawAll() {
                fr.removeAllViews()
                fr.addView(a.chip("Find all solutions", findAll) { findAll = !findAll; Store.setBool("pso_all", findAll); drawAll() })
            }
            drawAll()
            set.addView(fr)
        }
        col.addView(set)

        val status = a.label("", 14f, C.ACCENT2, true)
        status.setPadding(a.dp(22), a.dp(4), a.dp(22), a.dp(4))
        val out = a.vbox()
        val runBtn = a.pill("▶  Run the swarm") {}
        runBtn.setOnClickListener {
            if (running) { cancel = true; return@setOnClickListener }
            Store.setStr("pso_main_$mode", main.text.toString())
            Store.setStr("pso_rng_$mode", ranges.text.toString())
            Store.setStr("pso_extra_$mode", extra.text.toString())
            Store.setStr("pso_np", np.text.toString()); Store.setStr("pso_it", steps.text.toString()); Store.setStr("pso_mu", mu.text.toString())
            val settings = Pso.Settings(
                particles = np.text.toString().toIntOrNull() ?: 40,
                iterations = steps.text.toString().toIntOrNull() ?: 400,
                mutation = ((mu.text.toString().toDoubleOrNull() ?: 10.0) / 100).coerceIn(0.0, 1.0)
            )
            out.removeAllViews()
            run(mode, main.text.toString(), ranges.text.toString(), extra.text.toString(), maximize, findAll, settings, status, out, runBtn)
        }
        col.addView(runBtn.lin(l = a.dp(16), t = a.dp(10), r = a.dp(16)))
        col.addView(status)
        col.addView(out)

        col.addView(a.section("HOW THE MUTATED SWARM WORKS"))
        col.addView(a.note(
            "• 40 'particles' fly over the search area. Each remembers its best spot and is pulled to it and to the swarm's best.\n" +
            "• Early on they explore (high inertia, trust themselves); later they settle (low inertia, trust the swarm).\n" +
            "• Mutation: random Gaussian jumps keep particles from bunching up too early.\n" +
            "• A long-tailed Cauchy jump of the best point can leap out of a local valley; it's kept only if it's better.\n" +
            "• If nothing improves for 25 steps, the worst fifth of the swarm restarts somewhere new.\n" +
            "• At the end, a Nelder–Mead polish adds many correct digits.\n" +
            "No derivatives needed, so it works on kinks, jumps, tables, if(…) and integrals inside formulas."
        ))
        a.onLeave = { cancel = true }
        return sv
    }

    private fun threadEval(): Eval {
        val e = Eval(false)
        e.fns.putAll(Engine.ev.fns)
        e.vars.putAll(Engine.ev.vars)
        return e
    }

    private fun autoNames(texts: List<String>, ev: Eval, skip: Set<String>): List<String> =
        texts.flatMap { t -> Regex("[A-Za-z_][A-Za-z0-9_]*").findAll(t).map { m -> m.value }.toList() }
            .filter { it !in Names.FUNCS && it !in Names.CONSTS && it !in skip && it !in ev.vars && it !in ev.fns }
            .distinct()

    private fun run(
        mode: Int, mainText: String, rangeText: String, extraText: String, maximize: Boolean, findAll: Boolean,
        s: Pso.Settings, status: TextView, out: LinearLayout, btn: TextView
    ) {
        cancel = false
        running = true
        btn.text = "■  Stop"
        status.text = "Starting…"
        val t = Thread {
            try {
                val ev = threadEval()
                val cards: () -> List<View> = when (mode) {
                    0 -> optimise(ev, mainText, rangeText, extraText, maximize, s, status)
                    1 -> solve(ev, mainText, rangeText, findAll, s, status)
                    else -> fit(ev, mainText, rangeText, extraText, s, status)
                }
                a.handler.post { if (!a.isFinishing) { cards().forEach { out.addView(it) }; status.text = "✔ Done" } }
            } catch (_: Pso.Cancelled) {
                a.handler.post { status.text = "Stopped" }
            } catch (e: CalcError) {
                a.handler.post { out.addView(a.errorCard(e.message ?: "Error")); status.text = "" }
            } catch (e: Throwable) {
                a.handler.post { out.addView(a.errorCard("Problem: ${e.message ?: e.javaClass.simpleName}")); status.text = "" }
            } finally {
                a.handler.post { running = false; btn.text = "▶  Run the swarm" }
            }
        }
        t.priority = Thread.NORM_PRIORITY - 1
        t.start()
    }

    private fun progress(status: TextView, label: String): (Int, Double) -> Unit {
        var last = 0L
        return { step, best ->
            val now = System.currentTimeMillis()
            if (now - last > 120) {
                last = now
                a.handler.post { status.text = "$label  step $step · best ${Show.num(best, 8)}" }
            }
        }
    }

    private fun ranges(text: String, names: List<String>, ev: Eval, def: Pair<Double, Double>): List<Pso.VarRange> {
        val given = if (text.isBlank()) emptyList() else Pso.parseRanges(text, ev)
        val out = ArrayList<Pso.VarRange>()
        for (n in names) out.add(given.firstOrNull { it.name == n } ?: Pso.VarRange(n, def.first, def.second))
        // ranges for names that only appear in the range list are kept too
        for (g in given) if (out.none { it.name == g.name }) out.add(g)
        return out
    }

    private fun setVars(ev: Eval, rs: List<Pso.VarRange>, x: DoubleArray) {
        for (i in rs.indices) ev.vars[rs[i].name] = x[i]
    }

    // ------------------------------------------------------------ 0: optimise

    private fun optimise(ev: Eval, objText: String, rangeText: String, condText: String, maximize: Boolean, s: Pso.Settings, status: TextView): () -> List<View> {
        if (objText.isBlank()) throw CalcError("Type the formula to optimise")
        val condLines = condText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val rangeNames = if (rangeText.isBlank()) emptyList() else Pso.parseRanges(rangeText, ev).map { it.name }
        val names = (rangeNames + autoNames(listOf(objText) + condLines, ev, emptySet())).distinct()
        if (names.isEmpty()) throw CalcError("No variables found in the formula")
        val rs = ranges(rangeText, names, ev, -10.0 to 10.0)
        val known = rs.map { it.name }.toSet()
        val obj = Parser.parse(objText.replace("\n", " "), known, ev.fns.keys)
        val conds = condLines.map { line ->
            val ops = listOf("<=", ">=", "≤", "≥", "<", ">", "=")
            val op = ops.firstOrNull { line.contains(it) } ?: throw CalcError("A condition needs <=, >= or =: $line")
            val i = line.indexOf(op)
            val l = Parser.parse(line.substring(0, i), known, ev.fns.keys)
            val r = Parser.parse(line.substring(i + op.length), known, ev.fns.keys)
            Pso.Constraint(Node.Bin('-', l, r), when (op) { "<=", "≤", "<" -> "<="; ">=", "≥", ">" -> ">="; else -> "=" }, line)
        }
        val sign = if (maximize) -1.0 else 1.0
        val f: (DoubleArray) -> Double = { x ->
            setVars(ev, rs, x)
            val v = ev.eval(obj)
            var pen = 0.0
            for (c in conds) { val g = Pso.violation(c, ev); pen += g * g * 1e8 + g * 1e3 }
            if (v.isNaN()) Double.NaN else sign * v + pen
        }
        val lo = DoubleArray(rs.size) { rs[it].lo }
        val hi = DoubleArray(rs.size) { rs[it].hi }
        val res = Pso.minimize(lo, hi, f, s, { cancel }, progress(status, "🐝"))
        setVars(ev, rs, res.best)
        val value = ev.eval(obj)
        val viol = conds.map { it to Pso.violation(it, ev) }
        return {
            val card = a.card(C.CARD2)
            card.addView(a.label(if (maximize) "Highest value found" else "Lowest value found", 13f, C.SUB, true))
            card.addView(a.label(Show.grouped(Calculus.clean(value)), 28f, C.ACCENT, true))
            card.addView(a.label("at", 13f, C.SUB, true).lin(t = a.dp(6)))
            rs.forEachIndexed { i, r -> card.addView(a.label("${r.name} = ${Show.num(Calculus.clean(res.best[i]), 10)}", 20f, C.ACCENT2, true)) }
            for ((c, g) in viol) card.addView(a.resultRow(c.text, if (g < 1e-6) "✔ met" else "✗ off by ${Show.num(g, 4)}", if (g < 1e-6) C.GREEN else C.RED))
            rs.forEachIndexed { i, r ->
                val edge = abs(res.best[i] - r.lo) < 1e-6 * (r.hi - r.lo) || abs(res.best[i] - r.hi) < 1e-6 * (r.hi - r.lo)
                if (edge) card.addView(a.label("⚠ ${r.name} is at the edge of its range. Widen the range and run again.", 13f, C.ORANGE))
            }
            listOf(card, saveButton(rs.map { it.name }, res.best), stats(res))
        }
    }

    // ------------------------------------------------------------ 1: solve systems

    private fun solve(ev: Eval, text: String, rangeText: String, findAll: Boolean, s: Pso.Settings, status: TextView): () -> List<View> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) throw CalcError("Type the equations, one per line")
        val rangeNames = if (rangeText.isBlank()) emptyList() else Pso.parseRanges(rangeText, ev).map { it.name }
        val names = (rangeNames + autoNames(lines, ev, emptySet())).distinct()
        if (names.isEmpty()) throw CalcError("No unknowns found")
        val rs = ranges(rangeText, names, ev, -10.0 to 10.0)
        val known = rs.map { it.name }.toSet()
        val eqs = lines.map { l ->
            val p = l.split("=")
            if (p.size > 2) throw CalcError("One = per equation: $l")
            if (p.size == 2) Node.Bin('-', Parser.parse(p[0], known, ev.fns.keys), Parser.parse(p[1], known, ev.fns.keys))
            else Parser.parse(p[0], known, ev.fns.keys)
        }
        val resid: (DoubleArray) -> DoubleArray = { x -> setVars(ev, rs, x); DoubleArray(eqs.size) { ev.eval(eqs[it]) } }
        val f: (DoubleArray) -> Double = { x -> resid(x).sumOf { it * it } }
        val lo = DoubleArray(rs.size) { rs[it].lo }
        val hi = DoubleArray(rs.size) { rs[it].hi }
        val runs = if (findAll) 8 else 1
        val sols = ArrayList<DoubleArray>()
        var lastRes: Pso.Result? = null
        var totalEvals = 0
        for (k in 0 until runs) {
            if (cancel) throw Pso.Cancelled()
            // later runs avoid solutions already found (a "tabu" bump), so the swarm looks elsewhere
            val found = ArrayList(sols)
            val g: (DoubleArray) -> Double = { x ->
                var v = f(x)
                for (sol in found) {
                    var d2 = 0.0
                    for (i in x.indices) { val dd = (x[i] - sol[i]) / (hi[i] - lo[i]); d2 += dd * dd }
                    v += 1.0 * kotlin.math.exp(-d2 / 1e-4)
                }
                v
            }
            val res = Pso.minimize(lo, hi, g, Pso.Settings(s.particles, s.iterations, s.mutation, s.seed + k * 7919), { cancel },
                progress(status, "🧩 run ${k + 1}/$runs"))
            totalEvals += res.evals
            lastRes = res
            // Newton polish on the true equations
            val pol = Algebra.newtonPolish(resid, res.best, eqs.size) ?: res.best
            val err = sqrt(f(pol))
            if (err < 1e-6 && pol.indices.all { pol[it] >= lo[it] - 1e-9 && pol[it] <= hi[it] + 1e-9 } &&
                sols.none { sol -> sol.indices.all { abs(sol[it] - pol[it]) < 1e-5 * max(1.0, abs(pol[it])) } }) sols.add(pol)
        }
        val last = lastRes!!
        return {
            val card = a.card(C.CARD2)
            if (sols.isEmpty()) {
                card.addView(a.label("No exact solution found in these ranges.", 16f, C.RED, true))
                card.addView(a.label("Closest point (least squares):", 13f, C.SUB).lin(t = a.dp(6)))
                rs.forEachIndexed { i, r -> card.addView(a.label("${r.name} = ${Show.num(last.best[i], 10)}", 18f, C.ACCENT2, true)) }
                card.addView(a.resultRow("Remaining error", Show.num(sqrt(f(last.best)), 4)))
            } else {
                card.addView(a.label("${sols.size} solution${if (sols.size > 1) "s" else ""} found", 13f, C.SUB, true))
                sols.sortWith(compareBy<DoubleArray>({ it[0] }, { it.getOrElse(1) { 0.0 } }))
                sols.forEachIndexed { k, sol ->
                    card.addView(a.label("#${k + 1}:  " + rs.indices.joinToString(",  ") { "${rs[it].name} = ${Show.num(Calculus.clean(sol[it]), 9)}" },
                        17f, C.ACCENT, true).lin(t = a.dp(6)))
                }
            }
            card.addView(a.resultRow("Total evaluations", totalEvals.toString()))
            val views = ArrayList<View>()
            views.add(card)
            if (sols.isNotEmpty()) views.add(saveButton(rs.map { it.name }, sols[0]))
            views.add(stats(last))
            views
        }
    }

    // ------------------------------------------------------------ 2: curve fit

    private fun fit(ev: Eval, modelText: String, rangeText: String, dataText: String, s: Pso.Settings, status: TextView): () -> List<View> {
        if (modelText.isBlank()) throw CalcError("Type the model, e.g. a*x^b")
        val pts = dataText.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val p = line.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
            if (p.size < 2) throw CalcError("Each data line needs x and y: '$line'")
            ev.evalText(p[0]) to ev.evalText(p[1])
        }
        if (pts.size < 2) throw CalcError("Give at least 2 data points")
        val rangeNames = if (rangeText.isBlank()) emptyList() else Pso.parseRanges(rangeText, ev).map { it.name }
        val names = (rangeNames + autoNames(listOf(modelText), ev, setOf("x"))).distinct().filter { it != "x" }
        if (names.isEmpty()) throw CalcError("The model needs parameters (letters other than x), e.g. a*x + b")
        val rs = ranges(rangeText, names, ev, -100.0 to 100.0).filter { it.name != "x" }
        val known = rs.map { it.name }.toSet() + "x"
        val model = Parser.parse(modelText.replace("\n", " "), known, ev.fns.keys)
        val sse: (DoubleArray) -> Double = { p ->
            setVars(ev, rs, p)
            var e = 0.0
            for ((x, y) in pts) {
                ev.vars["x"] = x
                val m = ev.eval(model)
                e += (y - m) * (y - m)
            }
            e
        }
        val lo = DoubleArray(rs.size) { rs[it].lo }
        val hi = DoubleArray(rs.size) { rs[it].hi }
        val res = Pso.minimize(lo, hi, sse, s, { cancel }, progress(status, "📈"))
        val best = res.best
        val e = sse(best)
        val my = pts.map { it.second }.average()
        val sst = pts.sumOf { (it.second - my) * (it.second - my) }
        val r2 = if (sst == 0.0) 1.0 else 1 - e / sst
        val rmse = sqrt(e / pts.size)
        setVars(ev, rs, best)
        val table = StringBuilder("       x          y      model\n")
        for ((x, y) in pts.take(30)) {
            ev.vars["x"] = x
            table.append(String.format(java.util.Locale.US, "%8.4g %10.5g %10.5g\n", x, y, ev.eval(model)))
        }
        return {
            val card = a.card(C.CARD2)
            card.addView(a.label("Best parameters", 13f, C.SUB, true))
            rs.forEachIndexed { i, r -> card.addView(a.label("${r.name} = ${Show.num(Calculus.clean(best[i]), 9)}", 21f, C.ACCENT, true)) }
            card.addView(a.resultRow("R² (1 = perfect)", Show.num(r2, 8), if (r2 > 0.95) C.GREEN else C.ORANGE))
            card.addView(a.resultRow("RMSE", Show.num(rmse, 6)))
            card.addView(a.resultRow("Sum of squared errors", Show.num(e, 6)))
            var formula = modelText
            for ((i, r) in rs.withIndex()) formula = formula.replace(Regex("\\b${Regex.escape(r.name)}\\b"), "(" + Show.num(best[i], 6) + ")")
            card.addView(a.label("y = " + Show.prettyText(formula), 14f, C.ACCENT2).lin(t = a.dp(8)))
            val tc = a.card()
            tc.addView(a.label("Data vs model", 13f, C.SUB, true))
            tc.addView(a.mono(table.toString(), 12f))
            listOf(card, tc, saveButton(rs.map { it.name }, best), stats(res))
        }
    }

    // ------------------------------------------------------------ shared result views

    private fun saveButton(names: List<String>, values: DoubleArray): View =
        a.pill("📦 Save as calculator variables", C.KEY_OP) {
            names.forEachIndexed { i, n -> if (n !in Names.FUNCS && n !in Names.CONSTS) Engine.ev.vars[n] = Calculus.clean(values[i]) }
            Engine.save()
            a.toast("Saved: ${names.joinToString(", ")}. Use them in the Calc tab.")
        }.lin(l = a.dp(16), t = a.dp(4), r = a.dp(16), b = a.dp(4))

    private fun stats(r: Pso.Result): View {
        val c = a.card()
        c.addView(a.label("How the swarm did", 13f, C.SUB, true))
        c.addView(a.resultRow("Function evaluations", r.evals.toString()))
        c.addView(a.resultRow("Time", "${r.millis} ms"))
        c.addView(a.resultRow("Swarm restarts (escaped stagnation)", r.restarts.toString()))
        c.addView(a.resultRow("Cauchy jumps that found better spots", r.cauchyWins.toString()))
        val ch = ChartView(a, r.history)
        c.addView(ch, LinearLayout.LayoutParams(MATCH, a.dp(120)).also { it.setMargins(0, a.dp(8), 0, 0) })
        return c
    }
}
