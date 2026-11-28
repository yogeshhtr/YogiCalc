package com.yogi.calc

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Cx(val re: Double, val im: Double = 0.0) {
    operator fun plus(o: Cx) = Cx(re + o.re, im + o.im)
    operator fun minus(o: Cx) = Cx(re - o.re, im - o.im)
    operator fun times(o: Cx) = Cx(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun div(o: Cx): Cx {
        val d = o.re * o.re + o.im * o.im
        return Cx((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
    }
    fun abs() = Math.hypot(re, im)
    fun isReal(tol: Double = 1e-9) = abs(im) <= tol * max(1.0, abs(re))

    fun show(): String {
        val r = Calculus.clean(re)
        val i = Calculus.clean(im)
        if (isReal()) return Show.num(r, 10)
        val rs = if (abs(r) < 1e-12) "" else Show.num(r, 10)
        val mag = abs(i)
        val ims = (if (mag == 1.0) "" else Show.num(mag, 10)) + "i"
        return when {
            rs.isEmpty() -> (if (i < 0) "−" else "") + ims
            i < 0 -> "$rs − $ims"
            else -> "$rs + $ims"
        }
    }
}

object Algebra {

    // ------------------------------------------------------------ polynomials

    /** All roots (complex too) of c[0]·xⁿ + c[1]·xⁿ⁻¹ + … + c[n]. Durand–Kerner, then Newton polish. */
    fun polyRoots(coefs: List<Double>): List<Cx> {
        var c = coefs.dropWhile { it == 0.0 }
        if (c.size < 2) throw CalcError("Give at least 2 numbers, e.g. 1, -3, 2 for x² − 3x + 2")
        // zero roots
        val zeros = c.reversed().takeWhile { it == 0.0 }.size
        c = c.dropLast(zeros)
        val out = ArrayList<Cx>()
        repeat(zeros) { out.add(Cx(0.0)) }
        val n = c.size - 1
        if (n == 0) return out
        val a = c.map { it / c[0] }   // monic
        if (n == 1) { out.add(Cx(-a[1])); return out }
        if (n == 2) {
            val b = a[1]; val cc = a[2]
            val disc = b * b - 4 * cc
            if (disc >= 0) {
                // stable quadratic formula
                val q = -0.5 * (b + Math.copySign(sqrt(disc), b))
                val r1 = if (q != 0.0) cc / q else 0.0
                val r2 = q
                out.add(Cx(r2)); out.add(Cx(r1))
            } else {
                out.add(Cx(-b / 2, sqrt(-disc) / 2)); out.add(Cx(-b / 2, -sqrt(-disc) / 2))
            }
            return out.sortedWith(compareBy({ it.re }, { it.im }))
        }
        fun p(z: Cx): Cx {
            var r = Cx(1.0)
            for (k in 1..n) r = r * z + Cx(a[k])
            return r
        }
        val bound = 1 + a.drop(1).maxOf { abs(it) }
        val z = Array(n) { k ->
            val ang = 2 * Math.PI * k / n + 0.4
            Cx(bound * 0.9 * cos(ang), bound * 0.9 * sin(ang))
        }
        for (iter in 0 until 2000) {
            var change = 0.0
            for (i in 0 until n) {
                var den = Cx(1.0)
                for (j in 0 until n) if (j != i) den = den * (z[i] - z[j])
                val step = p(z[i]) / den
                if (step.re.isNaN()) continue
                z[i] = z[i] - step
                change = max(change, step.abs())
            }
            if (change < 1e-15 * bound) break
        }
        // Newton polish on the original polynomial
        for (i in 0 until n) {
            var w = z[i]
            repeat(5) {
                var pv = Cx(1.0)
                var dv = Cx(0.0)
                for (k in 1..n) { dv = dv * w + pv; pv = pv * w + Cx(a[k]) }
                if (dv.abs() > 0) {
                    val nw = w - pv / dv
                    if (!nw.re.isNaN()) w = nw
                }
            }
            out.add(if (w.isReal(1e-8)) Cx(w.re) else w)
        }
        return out.sortedWith(compareBy({ it.re }, { it.im }))
    }

    /** "x³ − 6x² + 11x − 6" */
    fun polyText(c: List<Double>): String {
        val n = c.size - 1
        val sb = StringBuilder()
        c.forEachIndexed { i, v ->
            if (v == 0.0) return@forEachIndexed
            val k = n - i
            val mag = abs(v)
            if (sb.isEmpty()) { if (v < 0) sb.append("−") } else sb.append(if (v < 0) " − " else " + ")
            val cs = if (mag == 1.0 && k > 0) "" else Show.num(mag, 10)
            sb.append(cs)
            if (k >= 1) sb.append("x")
            if (k >= 2) sb.append(Show.sup(k.toString()))
        }
        return if (sb.isEmpty()) "0" else sb.toString()
    }

    // ------------------------------------------------------------ matrices

    fun parseMatrix(text: String, ev: Eval): Array<DoubleArray> {
        val rows = text.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) throw CalcError("Type the matrix, one row per line")
        val m = rows.map { row ->
            row.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }.map { cell ->
                try { ev.evalText(cell) } catch (e: CalcError) { throw CalcError("Can't read '$cell': ${e.message}") }
            }.toDoubleArray()
        }
        val w = m[0].size
        if (m.any { it.size != w }) throw CalcError("Every row needs the same number of values")
        return m.toTypedArray()
    }

    fun show(m: Array<DoubleArray>): String {
        val cells = m.map { r -> r.map { Show.num(Calculus.clean(if (abs(it) < 1e-12) 0.0 else it), 7) } }
        val w = cells.flatten().maxOfOrNull { it.length } ?: 1
        return cells.joinToString("\n") { r -> "[ " + r.joinToString("  ") { it.padStart(w) } + " ]" }
    }

    fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
        if (a[0].size != b.size) throw CalcError("A×B: A needs as many columns (${a[0].size}) as B has rows (${b.size})")
        return Array(a.size) { i -> DoubleArray(b[0].size) { j -> (b.indices).sumOf { k -> a[i][k] * b[k][j] } } }
    }

    fun add(a: Array<DoubleArray>, b: Array<DoubleArray>, sign: Double): Array<DoubleArray> {
        if (a.size != b.size || a[0].size != b[0].size) throw CalcError("A and B must be the same size")
        return Array(a.size) { i -> DoubleArray(a[0].size) { j -> a[i][j] + sign * b[i][j] } }
    }

    fun transpose(a: Array<DoubleArray>) = Array(a[0].size) { j -> DoubleArray(a.size) { i -> a[i][j] } }

    private fun square(a: Array<DoubleArray>, what: String) {
        if (a.size != a[0].size) throw CalcError("$what needs a square matrix")
    }

    fun det(a0: Array<DoubleArray>): Double {
        square(a0, "Determinant")
        val a = a0.map { it.clone() }.toTypedArray()
        val n = a.size
        var d = 1.0
        for (c in 0 until n) {
            var p = c
            for (r in c + 1 until n) if (abs(a[r][c]) > abs(a[p][c])) p = r
            if (a[p][c] == 0.0) return 0.0
            if (p != c) { val t = a[p]; a[p] = a[c]; a[c] = t; d = -d }
            d *= a[c][c]
            for (r in c + 1 until n) {
                val f = a[r][c] / a[c][c]
                for (k in c until n) a[r][k] -= f * a[c][k]
            }
        }
        return d
    }

    /** Reduced row echelon form; returns (matrix, rank). */
    fun rref(a0: Array<DoubleArray>): Pair<Array<DoubleArray>, Int> {
        val a = a0.map { it.clone() }.toTypedArray()
        val rows = a.size
        val cols = a[0].size
        val scale = max(1.0, a.maxOf { r -> r.maxOf { abs(it) } })
        var r = 0
        for (c in 0 until cols) {
            if (r >= rows) break
            var p = r
            for (i in r + 1 until rows) if (abs(a[i][c]) > abs(a[p][c])) p = i
            if (abs(a[p][c]) < 1e-11 * scale) continue
            val t = a[p]; a[p] = a[r]; a[r] = t
            val pv = a[r][c]
            for (k in 0 until cols) a[r][k] /= pv
            for (i in 0 until rows) if (i != r) {
                val f = a[i][c]
                if (f != 0.0) for (k in 0 until cols) a[i][k] -= f * a[r][k]
            }
            r++
        }
        return a to r
    }

    fun inverse(a: Array<DoubleArray>): Array<DoubleArray> {
        square(a, "Inverse")
        val n = a.size
        val aug = Array(n) { i -> DoubleArray(2 * n) { j -> if (j < n) a[i][j] else if (j - n == i) 1.0 else 0.0 } }
        val (r, rank) = rref(aug)
        if (rank < n || (0 until n).any { abs(r[it][it] - 1.0) > 1e-9 }) throw CalcError("This matrix has no inverse (determinant is 0)")
        return Array(n) { i -> DoubleArray(n) { j -> r[i][j + n] } }
    }

    fun power(a: Array<DoubleArray>, k: Int): Array<DoubleArray> {
        square(a, "A^n")
        var base = if (k < 0) inverse(a) else a
        var e = abs(k)
        var res = Array(a.size) { i -> DoubleArray(a.size) { j -> if (i == j) 1.0 else 0.0 } }
        while (e > 0) {
            if (e and 1 == 1) res = mul(res, base)
            base = mul(base, base)
            e = e shr 1
        }
        return res
    }

    /** Eigenvalues via the characteristic polynomial (Faddeev–LeVerrier) and its roots. */
    fun eigen(a: Array<DoubleArray>): Pair<List<Double>, List<Cx>> {
        square(a, "Eigenvalues")
        val n = a.size
        if (n > 10) throw CalcError("Eigenvalues: up to 10×10")
        val coefs = DoubleArray(n + 1)
        coefs[0] = 1.0
        var m = Array(n) { DoubleArray(n) }   // M0 = 0
        val id = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        for (k in 1..n) {
            // M_k = A·M_{k-1} + c_{k-1}·I
            val am = mul(a, m)
            m = Array(n) { i -> DoubleArray(n) { j -> am[i][j] + coefs[k - 1] * id[i][j] } }
            val amk = mul(a, m)
            var tr = 0.0
            for (i in 0 until n) tr += amk[i][i]
            coefs[k] = -tr / k
        }
        val c = coefs.toList()
        return c to polyRoots(c)
    }

    // ------------------------------------------------------------ equation systems

    class SystemResult(val names: List<String>, val values: DoubleArray, val linear: Boolean, val note: String, val residual: Double)

    /**
     * Solves lines like "2x + y = 5". Linear systems exactly (Gauss–Jordan);
     * anything else by Newton's method from many starting points.
     */
    fun solveSystem(lines: List<String>, ev: Eval): SystemResult {
        val eqs = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (eqs.isEmpty()) throw CalcError("Type one equation per line, like  2x + y = 5")
        val nodes = eqs.map { eqNode(it, ev) }
        val names = LinkedHashSet<String>()
        nodes.forEach { n -> n.freeVars().forEach { if (it !in ev.vars) names.add(it) } }
        val vs = names.toList().sorted()
        if (vs.isEmpty()) throw CalcError("No unknowns found")
        val n = vs.size
        val h: (DoubleArray) -> DoubleArray = { x ->
            vs.forEachIndexed { i, v -> ev.vars[v] = x[i] }
            DoubleArray(nodes.size) { ev.eval(nodes[it]) }
        }
        try {
            // linear?  h(x) = A x − b  ⇒ columns from unit vectors
            val zero = DoubleArray(n)
            val b0 = h(zero)
            val cols = Array(n) { j -> val e = DoubleArray(n); e[j] = 1.0; val r = h(e); DoubleArray(nodes.size) { r[it] - b0[it] } }
            val test = DoubleArray(n) { 0.37 + 1.3 * it }
            val ht = h(test)
            var linear = b0.all { !it.isNaN() }
            for (i in nodes.indices) {
                var pred = b0[i]
                for (j in 0 until n) pred += cols[j][i] * test[j]
                if (abs(pred - ht[i]) > 1e-8 * max(1.0, abs(ht[i]))) linear = false
            }
            if (linear) {
                val aug = Array(nodes.size) { i -> DoubleArray(n + 1) { j -> if (j < n) cols[j][i] else -b0[i] } }
                val (r, rank) = rref(aug)
                val coefRank = rref(Array(nodes.size) { i -> DoubleArray(n) { j -> cols[j][i] } }).second
                if (rank > coefRank) throw CalcError("No solution: the equations contradict each other")
                if (coefRank < n) {
                    // infinitely many: show the free ones as 0
                    val x = DoubleArray(n)
                    for (i in 0 until rank) {
                        val lead = (0 until n).firstOrNull { abs(r[i][it]) > 1e-9 } ?: continue
                        x[lead] = r[i][n]
                    }
                    return SystemResult(vs, x, true, "Infinitely many solutions (${n - coefRank} free). One of them:", 0.0)
                }
                val x = DoubleArray(n)
                for (i in 0 until n) {
                    val lead = (0 until n).first { abs(r[i][it]) > 1e-9 }
                    x[lead] = Calculus.clean(r[i][n])
                }
                return SystemResult(vs, x, true, "One exact solution", 0.0)
            }
            // nonlinear: Newton from several starts
            var best: DoubleArray? = null
            var bestRes = Double.MAX_VALUE
            val rnd = java.util.Random(7)
            for (start in 0 until 60) {
                val x = DoubleArray(n) { if (start == 0) 1.0 else (rnd.nextDouble() * 2 - 1) * 10.0.pow(rnd.nextInt(3)) }
                val r = newton(h, x, nodes.size)
                if (r != null) {
                    val res = norm(h(r))
                    if (res < bestRes) { bestRes = res; best = r }
                    if (res < 1e-12) break
                }
            }
            if (best == null || bestRes > 1e-6) throw CalcError("No solution found (try the PSO tab for hard systems)")
            return SystemResult(vs, DoubleArray(n) { Calculus.clean(best!![it]) }, false, "Solved by Newton's method", bestRes)
        } finally {
            vs.forEach { ev.vars.remove(it) }
        }
    }

    /** "lhs = rhs" → lhs − rhs */
    fun eqNode(s: String, ev: Eval): Node {
        val parts = s.split("=")
        return when (parts.size) {
            1 -> ev.parse(parts[0])
            2 -> Node.Bin('-', ev.parse(parts[0]), ev.parse(parts[1]))
            else -> throw CalcError("Use one = per equation")
        }
    }

    private fun norm(v: DoubleArray) = sqrt(v.sumOf { it * it })

    /** Newton / Gauss–Newton refinement of a system h(x) = 0 from x0 (null if it fails). */
    fun newtonPolish(h: (DoubleArray) -> DoubleArray, x0: DoubleArray, m: Int): DoubleArray? = try { newton(h, x0, m) } catch (_: CalcError) { null }

    private fun newton(h: (DoubleArray) -> DoubleArray, x0: DoubleArray, m: Int): DoubleArray? {
        val n = x0.size
        var x = x0.clone()
        for (iter in 0 until 80) {
            val fx = h(x)
            if (fx.any { it.isNaN() || it.isInfinite() }) return null
            if (norm(fx) < 1e-14) return x
            // Jacobian (m × n)
            val jac = Array(m) { DoubleArray(n) }
            for (j in 0 until n) {
                val step = 1e-7 * max(1.0, abs(x[j]))
                val xp = x.clone(); xp[j] += step
                val fp = h(xp)
                for (i in 0 until m) jac[i][j] = (fp[i] - fx[i]) / step
            }
            // least squares step: (JᵀJ + λI) d = −Jᵀ f
            val jtj = Array(n) { a -> DoubleArray(n) { b -> (0 until m).sumOf { jac[it][a] * jac[it][b] } + if (a == b) 1e-12 else 0.0 } }
            val rhs = DoubleArray(n) { a -> -(0 until m).sumOf { jac[it][a] * fx[it] } }
            val aug = Array(n) { i -> DoubleArray(n + 1) { j -> if (j < n) jtj[i][j] else rhs[i] } }
            val (r, rank) = rref(aug)
            if (rank < n) return null
            val d = DoubleArray(n) { r[it][n] }
            // damped step
            var t = 1.0
            val f0 = norm(fx)
            var nx = x
            for (k in 0 until 20) {
                nx = DoubleArray(n) { x[it] + t * d[it] }
                val fn = h(nx)
                if (fn.none { it.isNaN() } && norm(fn) < f0) break
                t /= 2
            }
            if (norm(DoubleArray(n) { nx[it] - x[it] }) < 1e-15 * max(1.0, norm(x))) { x = nx; break }
            x = nx
        }
        return x
    }

    // ------------------------------------------------------------ statistics

    fun parseList(s: String, ev: Eval): DoubleArray =
        s.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }.map {
            try { ev.evalText(it) } catch (e: CalcError) { throw CalcError("Can't read '$it'") }
        }.toDoubleArray()

    fun quantile(sorted: DoubleArray, q: Double): Double {
        if (sorted.size == 1) return sorted[0]
        val pos = q * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        return sorted[lo] + (pos - lo) * (sorted[hi] - sorted[lo])
    }

    /** Rows of (name, value) describing one list of numbers. */
    fun describe(x: DoubleArray): List<Pair<String, String>> {
        val n = x.size
        if (n == 0) throw CalcError("No numbers")
        val s = x.sorted().toDoubleArray()
        val mean = x.average()
        val ss = x.sumOf { (it - mean) * (it - mean) }
        val counts = x.groupBy { it }.mapValues { it.value.size }
        val top = counts.values.maxOrNull() ?: 1
        val mode = if (top == 1) "none" else counts.filter { it.value == top }.keys.sorted().joinToString(", ") { Show.num(it) }
        val out = ArrayList<Pair<String, String>>()
        fun add(k: String, v: Double) = out.add(k to Show.num(Calculus.clean(v), 10))
        add("Count n", n.toDouble())
        add("Sum Σx", x.sum())
        add("Sum of squares Σx²", x.sumOf { it * it })
        add("Mean x̄", mean)
        add("Median", quantile(s, 0.5))
        out.add("Mode" to mode)
        add("Minimum", s[0])
        add("Maximum", s[n - 1])
        add("Range", s[n - 1] - s[0])
        add("Q1 (25%)", quantile(s, 0.25))
        add("Q3 (75%)", quantile(s, 0.75))
        add("IQR", quantile(s, 0.75) - quantile(s, 0.25))
        add("Variance σ² (population)", ss / n)
        add("Std dev σ (population)", sqrt(ss / n))
        if (n > 1) {
            add("Variance s² (sample)", ss / (n - 1))
            add("Std dev s (sample)", sqrt(ss / (n - 1)))
            add("Std error of mean", sqrt(ss / (n - 1)) / sqrt(n.toDouble()))
            add("Coeff. of variation %", 100 * sqrt(ss / (n - 1)) / mean)
        }
        if (x.all { it > 0 }) {
            add("Geometric mean", exp(x.sumOf { ln(it) } / n))
            add("Harmonic mean", n / x.sumOf { 1 / it })
        }
        if (n > 2) {
            val sd = sqrt(ss / n)
            if (sd > 0) {
                add("Skewness", x.sumOf { ((it - mean) / sd).pow(3) } / n)
                add("Kurtosis (excess)", x.sumOf { ((it - mean) / sd).pow(4) } / n - 3)
            }
        }
        return out
    }

    class Fit(val name: String, val formula: String, val r2: Double, val predict: (Double) -> Double)

    /** Linear, quadratic, exponential, power and log fits of y on x, best first. */
    fun fits(x: DoubleArray, y: DoubleArray): List<Fit> {
        if (x.size != y.size) throw CalcError("x has ${x.size} values but y has ${y.size}")
        if (x.size < 3) throw CalcError("Need at least 3 points")
        val out = ArrayList<Fit>()
        fun r2(p: (Double) -> Double): Double {
            val my = y.average()
            val sst = y.sumOf { (it - my) * (it - my) }
            val sse = x.indices.sumOf { (y[it] - p(x[it])).let { e -> e * e } }
            return if (sst == 0.0) 1.0 else 1 - sse / sst
        }
        fun n(v: Double) = Show.num(Calculus.clean(v), 7)
        // linear
        line(x, y)?.let { (a, b) ->
            val p = { t: Double -> a + b * t }
            out.add(Fit("Linear", "y = ${n(a)} + ${n(b)}·x", r2(p), p))
        }
        // quadratic (least squares through normal equations)
        polyFit(x, y, 2)?.let { c ->
            val p = { t: Double -> c[0] + c[1] * t + c[2] * t * t }
            out.add(Fit("Quadratic", "y = ${n(c[0])} + ${n(c[1])}·x + ${n(c[2])}·x²", r2(p), p))
        }
        polyFit(x, y, 3)?.let { c ->
            if (x.size > 4) {
                val p = { t: Double -> c[0] + c[1] * t + c[2] * t * t + c[3] * t * t * t }
                out.add(Fit("Cubic", "y = ${n(c[0])} + ${n(c[1])}·x + ${n(c[2])}·x² + ${n(c[3])}·x³", r2(p), p))
            }
        }
        if (y.all { it > 0 }) line(x, DoubleArray(y.size) { ln(y[it]) })?.let { (a, b) ->
            val p = { t: Double -> exp(a) * exp(b * t) }
            out.add(Fit("Exponential", "y = ${n(exp(a))}·e^(${n(b)}·x)", r2(p), p))
        }
        if (y.all { it > 0 } && x.all { it > 0 }) line(DoubleArray(x.size) { ln(x[it]) }, DoubleArray(y.size) { ln(y[it]) })?.let { (a, b) ->
            val p = { t: Double -> exp(a) * t.pow(b) }
            out.add(Fit("Power", "y = ${n(exp(a))}·x^${n(b)}", r2(p), p))
        }
        if (x.all { it > 0 }) line(DoubleArray(x.size) { ln(x[it]) }, y)?.let { (a, b) ->
            val p = { t: Double -> a + b * ln(t) }
            out.add(Fit("Logarithmic", "y = ${n(a)} + ${n(b)}·ln(x)", r2(p), p))
        }
        return out.sortedByDescending { if (it.r2.isNaN()) -1e9 else it.r2 }
    }

    fun correlation(x: DoubleArray, y: DoubleArray): Double {
        val mx = x.average(); val my = y.average()
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in x.indices) { sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx).pow(2); syy += (y[i] - my).pow(2) }
        return sxy / sqrt(sxx * syy)
    }

    private fun line(x: DoubleArray, y: DoubleArray): Pair<Double, Double>? {
        val mx = x.average(); val my = y.average()
        var sxy = 0.0; var sxx = 0.0
        for (i in x.indices) { sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx).pow(2) }
        if (sxx == 0.0) return null
        val b = sxy / sxx
        return (my - b * mx) to b
    }

    fun polyFit(x: DoubleArray, y: DoubleArray, deg: Int): DoubleArray? {
        if (x.size <= deg) return null
        val m = deg + 1
        val aug = Array(m) { i -> DoubleArray(m + 1) { j -> if (j < m) x.sumOf { it.pow(i + j) } else x.indices.sumOf { y[it] * x[it].pow(i) } } }
        val (r, rank) = rref(aug)
        if (rank < m) return null
        return DoubleArray(m) { r[it][m] }
    }

    /** Signed angle of a complex number (for polar form). */
    fun arg(c: Cx) = atan2(c.im, c.re)
}
