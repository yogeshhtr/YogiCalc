package com.yogi.calc

import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Mutated Particle Swarm Optimisation (MPSO), finished with a Nelder–Mead polish.
 *
 * Plain PSO: every particle remembers its own best spot and is pulled towards it and towards the
 * swarm's best spot. Plain PSO often gets stuck early in a local valley. The changes here:
 *  • inertia w falls from 0.9 to 0.4 (explore first, then settle)
 *  • time-varying pull: c1 2.5 → 0.5 (own memory), c2 0.5 → 2.5 (swarm), so the swarm agrees late
 *  • Gaussian mutation: each particle has a chance per step of a random jump that shrinks over time
 *  • Cauchy mutation of the global best: a long-tailed jump that can leap out of a local valley;
 *    kept only if it is better (greedy)
 *  • restart of the worst 20 % of particles when the best hasn't improved for 25 steps
 *  • a Nelder–Mead simplex polish of the final best, for many more correct digits
 */
object Pso {

    class Settings(
        val particles: Int = 40,
        val iterations: Int = 300,
        val mutation: Double = 0.10,
        val seed: Long = System.nanoTime()
    )

    class Result(
        val best: DoubleArray,
        val value: Double,
        val history: DoubleArray,
        val evals: Int,
        val restarts: Int,
        val cauchyWins: Int,
        val millis: Long
    )

    class Cancelled : Exception()

    fun minimize(
        lo: DoubleArray,
        hi: DoubleArray,
        f0: (DoubleArray) -> Double,
        s: Settings = Settings(),
        cancel: () -> Boolean = { false },
        progress: ((Int, Double) -> Unit)? = null
    ): Result {
        val t0 = System.currentTimeMillis()
        val dim = lo.size
        val rnd = Random(s.seed)
        var evals = 0
        val f: (DoubleArray) -> Double = { x ->
            evals++
            val v = try { f0(x) } catch (_: CalcError) { Double.NaN }
            if (v.isNaN()) 1e300 else v
        }
        val span = DoubleArray(dim) { hi[it] - lo[it] }
        val vmax = DoubleArray(dim) { 0.2 * span[it] }
        val np = s.particles.coerceIn(5, 500)
        val iters = s.iterations.coerceIn(10, 20000)

        val x = Array(np) { DoubleArray(dim) { d -> lo[d] + rnd.nextDouble() * span[d] } }
        val v = Array(np) { DoubleArray(dim) { d -> (rnd.nextDouble() * 2 - 1) * vmax[d] * 0.5 } }
        val fx = DoubleArray(np) { f(x[it]) }
        val pb = Array(np) { x[it].clone() }
        val fpb = fx.clone()
        var g = 0
        for (i in 1 until np) if (fpb[i] < fpb[g]) g = i
        var gb = pb[g].clone()
        var fgb = fpb[g]

        val history = DoubleArray(iters)
        var stall = 0
        var restarts = 0
        var cauchyWins = 0

        fun clampInto(p: DoubleArray, vel: DoubleArray?) {
            for (d in 0 until dim) {
                if (p[d] < lo[d]) { p[d] = lo[d] + (lo[d] - p[d]).coerceAtMost(span[d]) * rnd.nextDouble(); vel?.let { it[d] = -0.5 * it[d] } }
                if (p[d] > hi[d]) { p[d] = hi[d] - (p[d] - hi[d]).coerceAtMost(span[d]) * rnd.nextDouble(); vel?.let { it[d] = -0.5 * it[d] } }
                if (p[d] < lo[d]) p[d] = lo[d]
                if (p[d] > hi[d]) p[d] = hi[d]
            }
        }

        for (step in 0 until iters) {
            if (cancel()) throw Cancelled()
            val frac = step.toDouble() / iters
            val w = 0.9 - 0.5 * frac
            val c1 = 2.5 - 2.0 * frac
            val c2 = 0.5 + 2.0 * frac
            val sigma = 0.1 * (1 - frac) + 0.002
            val before = fgb

            for (i in 0 until np) {
                val xi = x[i]
                val vi = v[i]
                for (d in 0 until dim) {
                    var nv = w * vi[d] + c1 * rnd.nextDouble() * (pb[i][d] - xi[d]) + c2 * rnd.nextDouble() * (gb[d] - xi[d])
                    if (nv > vmax[d]) nv = vmax[d]
                    if (nv < -vmax[d]) nv = -vmax[d]
                    vi[d] = nv
                    xi[d] += nv
                }
                // Gaussian mutation
                if (rnd.nextDouble() < s.mutation) {
                    val d = rnd.nextInt(dim)
                    xi[d] += rnd.nextGaussian() * sigma * span[d]
                }
                clampInto(xi, vi)
                val fv = f(xi)
                fx[i] = fv
                if (fv < fpb[i]) {
                    fpb[i] = fv
                    System.arraycopy(xi, 0, pb[i], 0, dim)
                    if (fv < fgb) { fgb = fv; gb = xi.clone() }
                }
            }

            // Cauchy mutation of the global best (greedy)
            val trial = gb.clone()
            val scale = 0.3 * (1 - frac) + 0.001
            for (d in 0 until dim) {
                if (rnd.nextDouble() < max(0.3, 1.0 / dim)) {
                    trial[d] += tan(Math.PI * (rnd.nextDouble() - 0.5)) * scale * span[d] * 0.1
                }
            }
            clampInto(trial, null)
            val ft = f(trial)
            if (ft < fgb) { fgb = ft; gb = trial; cauchyWins++ }

            // stagnation → restart the worst fifth of the swarm
            stall = if (fgb < before - 1e-15 * max(1.0, abs(before))) 0 else stall + 1
            if (stall >= 25 && frac < 0.85) {
                stall = 0
                restarts++
                val order = (0 until np).sortedByDescending { fpb[it] }
                for (k in 0 until max(1, np / 5)) {
                    val i = order[k]
                    for (d in 0 until dim) {
                        x[i][d] = lo[d] + rnd.nextDouble() * span[d]
                        v[i][d] = (rnd.nextDouble() * 2 - 1) * vmax[d] * 0.5
                    }
                    fx[i] = f(x[i])
                    pb[i] = x[i].clone()
                    fpb[i] = fx[i]
                }
            }
            history[step] = fgb
            if (progress != null && (step % 10 == 0 || step == iters - 1)) progress(step + 1, fgb)
        }

        // local polish
        val (px, pf) = nelderMead(f, gb, lo, hi, 400 * dim + 400, cancel)
        if (pf < fgb) { gb = px; fgb = pf }
        return Result(gb, fgb, history, evals, restarts, cauchyWins, System.currentTimeMillis() - t0)
    }

    /** Nelder–Mead simplex search, kept inside the bounds. */
    fun nelderMead(
        f: (DoubleArray) -> Double, x0: DoubleArray, lo: DoubleArray, hi: DoubleArray, maxEvals: Int,
        cancel: () -> Boolean = { false }
    ): Pair<DoubleArray, Double> {
        val n = x0.size
        fun clip(p: DoubleArray): DoubleArray {
            for (d in 0 until n) p[d] = min(hi[d], max(lo[d], p[d]))
            return p
        }
        val pts = Array(n + 1) { i ->
            val p = x0.clone()
            if (i > 0) {
                val d = i - 1
                val step = 0.05 * max(abs(p[d]), 1e-3 * (hi[d] - lo[d])).let { if (it == 0.0) 1e-3 else it }
                p[d] += if (p[d] + step <= hi[d]) step else -step
            }
            clip(p)
        }
        val fv = DoubleArray(n + 1) { f(pts[it]) }
        var evals = n + 1
        while (evals < maxEvals) {
            if (cancel()) throw Cancelled()
            val order = (0..n).sortedBy { fv[it] }
            val best = order[0]
            val worst = order[n]
            val second = order[n - 1]
            if (abs(fv[worst] - fv[best]) <= 1e-15 * (abs(fv[best]) + 1e-300) && evals > 4 * n) break
            val c = DoubleArray(n)
            for (i in 0..n) if (i != worst) for (d in 0 until n) c[d] += pts[i][d] / n
            val xr = clip(DoubleArray(n) { c[it] + (c[it] - pts[worst][it]) })
            val fr = f(xr); evals++
            when {
                fr < fv[best] -> {
                    val xe = clip(DoubleArray(n) { c[it] + 2 * (c[it] - pts[worst][it]) })
                    val fe = f(xe); evals++
                    if (fe < fr) { pts[worst] = xe; fv[worst] = fe } else { pts[worst] = xr; fv[worst] = fr }
                }
                fr < fv[second] -> { pts[worst] = xr; fv[worst] = fr }
                else -> {
                    val xc = clip(DoubleArray(n) { c[it] + 0.5 * (pts[worst][it] - c[it]) })
                    val fc = f(xc); evals++
                    if (fc < fv[worst]) { pts[worst] = xc; fv[worst] = fc }
                    else {
                        // shrink towards the best
                        for (i in 0..n) if (i != best) {
                            for (d in 0 until n) pts[i][d] = pts[best][d] + 0.5 * (pts[i][d] - pts[best][d])
                            fv[i] = f(pts[i]); evals++
                        }
                    }
                }
            }
        }
        var b = 0
        for (i in 1..n) if (fv[i] < fv[b]) b = i
        return pts[b] to fv[b]
    }

    // ------------------------------------------------------------ problem building

    class Constraint(val node: Node, val kind: String, val text: String)

    /** "x + y <= 10" → (x + y) − 10 with kind "<=" */
    fun parseConstraint(s: String, ev: Eval): Constraint {
        val ops = listOf("<=", ">=", "≤", "≥", "<", ">", "=")
        for (op in ops) {
            val i = s.indexOf(op)
            if (i > 0) {
                val l = ev.parse(s.substring(0, i))
                val r = ev.parse(s.substring(i + op.length))
                val kind = when (op) { "<=", "≤", "<" -> "<="; ">=", "≥", ">" -> ">="; else -> "=" }
                return Constraint(Node.Bin('-', l, r), kind, s.trim())
            }
        }
        throw CalcError("A condition needs <=, >= or =, like  x + y <= 10")
    }

    /** How far a constraint is broken (0 = satisfied). */
    fun violation(c: Constraint, ev: Eval): Double {
        val g = ev.eval(c.node)
        if (g.isNaN()) return 1e6
        return when (c.kind) {
            "<=" -> max(0.0, g)
            ">=" -> max(0.0, -g)
            else -> abs(g)
        }
    }

    class VarRange(val name: String, val lo: Double, val hi: Double)

    /** Lines like "x  -10  10" or "d: 0.5 .. 5" */
    fun parseRanges(text: String, ev: Eval): List<VarRange> {
        val out = ArrayList<VarRange>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val parts = line.replace("..", " ").replace(":", " ").replace(",", " ").replace(Regex("\\bto\\b"), " ")
                .split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.size != 3) throw CalcError("Each range line: name  low  high   (e.g.  x  -10  10)")
            val lo = ev.evalText(parts[1])
            val hi = ev.evalText(parts[2])
            if (!(hi > lo)) throw CalcError("For ${parts[0]}: high must be bigger than low")
            out.add(VarRange(parts[0], lo, hi))
        }
        return out
    }

    fun rms(v: DoubleArray) = sqrt(v.sumOf { it * it } / max(1, v.size))
}
