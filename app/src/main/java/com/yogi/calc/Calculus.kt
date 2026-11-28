package com.yogi.calc

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/** Numerical calculus: integrals, derivatives, limits, series, roots and differential equations. */
object Calculus {

    class Integral(val value: Double, val error: Double, val evals: Int)

    // Gauss–Kronrod 7/15 nodes and weights (QUADPACK)
    private val XGK = doubleArrayOf(
        0.991455371120812639206854697526329, 0.949107912342758524526189684047851,
        0.864864423359769072789712788640926, 0.741531185599394439863864773280788,
        0.586087235467691130294144845693013, 0.405845151377397166906606412076961,
        0.207784955007898467600689403773245, 0.0
    )
    private val WGK = doubleArrayOf(
        0.022935322010529224963732008058970, 0.063092092629978553290700663189204,
        0.104790010322250183839876322541518, 0.140653259715525918745189590510238,
        0.169004726639267902826583426598550, 0.190350578064785409913256402421014,
        0.204432940075298892414161999234649, 0.209482141084727828012999174891714
    )
    private val WG = doubleArrayOf(
        0.129484966168869693270611432679082, 0.279705391489276667901467771423780,
        0.381830050505118944950369775488975, 0.417959183673469387755102040816327
    )

    /** Rounds away tiny numerical noise: 2.9999999999997 → 3. */
    fun clean(v: Double): Double {
        if (v.isNaN() || v.isInfinite()) return v
        val r = round(v)
        if (abs(v - r) < 1e-9 * max(1.0, abs(v))) return r
        return v
    }

    /** f(x), or the average of its neighbours where f has a hole (sin(x)/x at 0). */
    private fun safe(f: (Double) -> Double, x: Double): Double {
        val v = f(x)
        if (!v.isNaN() && !v.isInfinite()) return v
        val h = 1e-8 * (1 + abs(x))
        val w = 0.5 * (f(x - h) + f(x + h))
        return if (w.isNaN() || w.isInfinite()) v else w
    }

    private fun gk15(f: (Double) -> Double, a: Double, b: Double): DoubleArray {
        val c = 0.5 * (a + b)
        val hl = 0.5 * (b - a)
        val fc = safe(f, c)
        var resK = fc * WGK[7]
        var resG = fc * WG[3]
        for (j in 0 until 7) {
            val dx = hl * XGK[j]
            val s = safe(f, c - dx) + safe(f, c + dx)
            resK += WGK[j] * s
            if (j % 2 == 1) resG += WG[j / 2] * s
        }
        return doubleArrayOf(a, b, resK * hl, abs((resK - resG) * hl))
    }

    /** ∫ f(x) dx from a to b. Either limit may be ±∞. Adaptive Gauss–Kronrod. */
    fun integrate(f: (Double) -> Double, a: Double, b: Double, relTol: Double = 1e-11): Integral {
        if (a.isNaN() || b.isNaN()) throw CalcError("The limits must be numbers")
        if (a == b) return Integral(0.0, 0.0, 0)
        if (a > b) {
            val r = integrate(f, b, a, relTol)
            return Integral(-r.value, r.error, r.evals)
        }
        // map infinite ranges onto finite ones
        val g: (Double) -> Double
        val lo: Double
        val hi: Double
        when {
            a.isInfinite() && b.isInfinite() -> {
                g = { t -> val d = 1 - t * t; f(t / d) * (1 + t * t) / (d * d) }
                lo = -1.0; hi = 1.0
            }
            b.isInfinite() -> {
                g = { t -> val d = 1 - t; f(a + t / d) / (d * d) }
                lo = 0.0; hi = 1.0
            }
            a.isInfinite() -> {
                g = { t -> f(b - (1 - t) / t) / (t * t) }
                lo = 0.0; hi = 1.0
            }
            else -> { g = f; lo = a; hi = b }
        }

        val queue = PriorityQueue<DoubleArray>(64) { x, y -> y[3].compareTo(x[3]) }
        val first = gk15(g, lo, hi)
        queue.add(first)
        var total = first[2]
        var err = first[3]
        var evals = 15
        var pieces = 1
        while (err > max(1e-14, relTol * abs(total)) && pieces < 4000) {
            val worst = queue.poll() ?: break
            val mid = 0.5 * (worst[0] + worst[1])
            if (mid <= worst[0] || mid >= worst[1]) { queue.add(worst); break }   // can't split further
            val l = gk15(g, worst[0], mid)
            val r = gk15(g, mid, worst[1])
            total += l[2] + r[2] - worst[2]
            err += l[3] + r[3] - worst[3]
            queue.add(l)
            queue.add(r)
            evals += 30
            pieces++
        }
        // re-add for accuracy (avoids drift from the running sums)
        total = 0.0
        err = 0.0
        for (s in queue) { total += s[2]; err += s[3] }
        if (total.isNaN() || total.isInfinite() || (pieces >= 4000 && err > 1e-3 * max(1.0, abs(total))))
            throw CalcError("This integral doesn't settle to a number (it may diverge)")
        return Integral(total, err, evals)
    }

    /** Richardson extrapolation of an estimate that has error ~h² (Ridders' method). */
    private fun ridders(h0: Double, est: (Double) -> Double): Double {
        val con = 1.4
        val con2 = con * con
        val n = 10
        val a = Array(n) { DoubleArray(n) }
        var hh = h0
        a[0][0] = est(hh)
        var err = Double.MAX_VALUE
        var ans = a[0][0]
        for (i in 1 until n) {
            hh /= con
            a[0][i] = est(hh)
            var fac = con2
            for (j in 1..i) {
                a[j][i] = (a[j - 1][i] * fac - a[j - 1][i - 1]) / (fac - 1)
                fac *= con2
                val e = max(abs(a[j][i] - a[j - 1][i]), abs(a[j][i] - a[j - 1][i - 1]))
                if (e <= err) { err = e; ans = a[j][i] }
            }
            if (abs(a[i][i] - a[i - 1][i - 1]) >= 2 * err) break
        }
        return ans
    }

    /** f'(x) */
    fun derivative(f: (Double) -> Double, x: Double): Double {
        val h = 0.05 * max(1.0, abs(x))
        val d = ridders(h) { hh -> (f(x + hh) - f(x - hh)) / (2 * hh) }
        if (d.isNaN()) {
            // one-sided, for the edge of a domain (sqrt at 0)
            val e = 1e-6 * max(1.0, abs(x))
            val r = (f(x + e) - f(x)) / e
            if (!r.isNaN()) return r
        }
        return d
    }

    /** f''(x) */
    fun derivative2(f: (Double) -> Double, x: Double): Double {
        val fx = f(x)
        val h = 0.1 * max(1.0, abs(x))
        return ridders(h) { hh -> (f(x + hh) - 2 * fx + f(x - hh)) / (hh * hh) }
    }

    /** One-sided limit of g(h) as h → 0⁺, by extrapolating along h = 1/8, 1/16, … */
    private fun oneSide(g: (Double) -> Double): Double {
        val n = 16
        val vs = DoubleArray(n) { g(0.125 / 2.0.pow(it)) }
        val last = vs[n - 1]
        if (last.isInfinite()) return last
        // grows without bound: the steps stop shrinking (1/x: they double, ln x: they stay equal)
        var growing = abs(last) > 20
        for (i in n - 5 until n) {
            val d1 = vs[i] - vs[i - 1]
            val d0 = vs[i - 1] - vs[i - 2]
            if (d1.isNaN() || d0.isNaN() || d1 == 0.0 || d1 * d0 <= 0 || abs(d1) < 0.9 * abs(d0)) growing = false
        }
        if (growing) return if (vs[n - 1] > vs[n - 2]) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
        // Richardson table assuming error c1 h + c2 h² + …
        var best = last
        var bestDiff = Double.MAX_VALUE
        val t = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            t[i][0] = vs[i]
            if (t[i][0].isNaN()) continue
            for (j in 1..minOf(i, 6)) {
                val k = 2.0.pow(j)
                t[i][j] = t[i][j - 1] + (t[i][j - 1] - t[i - 1][j - 1]) / (k - 1)
                val d = abs(t[i][j] - t[i - 1][j - 1])
                if (!d.isNaN() && d < bestDiff) { bestDiff = d; best = t[i][j] }
            }
        }
        if (best.isNaN()) {
            // fall back to the smallest h that gave a number
            for (i in n - 1 downTo 0) if (!vs[i].isNaN()) return vs[i]
            return Double.NaN
        }
        if (bestDiff > 1e-4 * max(1.0, abs(best))) throw CalcError("No limit: the values keep jumping around")
        return best
    }

    /** lim f(x) as x → a. [side]: 0 both sides, 1 from above, -1 from below. a may be ±∞. */
    fun limit(f: (Double) -> Double, a: Double, side: Int = 0): Double {
        if (a.isInfinite()) {
            val s = if (a > 0) 1.0 else -1.0
            return oneSide { t -> f(s / (t * t * 64)) }   // x = ±1/(64t²) grows fast as t → 0
        }
        val right = if (side >= 0) oneSide { h -> f(a + h) } else Double.NaN
        val left = if (side <= 0) oneSide { h -> f(a - h) } else Double.NaN
        if (side > 0) return right
        if (side < 0) return left
        if (left.isNaN()) return right
        if (right.isNaN()) return left
        if (left == right) return left
        if (left.isInfinite() || right.isInfinite() ||
            abs(left - right) > 1e-6 * max(1.0, max(abs(left), abs(right)))
        ) throw CalcError("No limit: from the left → ${Show.num(clean(left), 8)}, from the right → ${Show.num(clean(right), 8)}")
        return 0.5 * (left + right)
    }

    /** Σ f(n) for whole n from a to b (b may be ∞). */
    fun sum(f: (Double) -> Double, a: Double, b: Double): Double {
        val from = ceil(a)
        if (b.isInfinite()) {
            if (b < 0) throw CalcError("The sum must go up to +∞")
            var s = 0.0
            var c = 0.0
            var n = from
            var quiet = 0
            var count = 0
            var alternating = 0
            var prevTerm = 0.0
            while (count < 200_000) {
                val term = f(n)
                if (term.isNaN()) throw CalcError("A term is undefined at n = ${Show.num(n)}")
                val y = term - c
                val t = s + y
                c = (t - s) - y
                s = t
                if (abs(term) <= 1e-17 * max(1e-300, abs(s))) { if (++quiet > 30) return s } else quiet = 0
                if (s.isInfinite()) throw CalcError("This series grows without limit")
                alternating = if (term * prevTerm < 0 && abs(term) <= abs(prevTerm)) alternating + 1 else 0
                prevTerm = term
                n += 1.0
                count++
            }
            val next = f(n)
            // alternating series (like (-1)^n/n): the average of two partial sums is far closer
            if (alternating > 1000) return s + 0.5 * next
            // slow series (like 1/n²): add the tail by Euler–Maclaurin: ∫ₙ^∞ f + f(n)/2 − f'(n)/12
            val tail = try {
                integrate(f, n, Double.POSITIVE_INFINITY).value + 0.5 * next - derivative(f, n) / 12
            } catch (_: Exception) { Double.NaN }
            if (tail.isNaN() || abs(tail) > 1e-2 * max(1.0, abs(s))) throw CalcError("This series doesn't seem to settle to a number")
            return s + tail
        }
        val to = floor(b)
        if (to - from > 2_000_000) throw CalcError("Too many terms (over 2 million)")
        var s = 0.0
        var c = 0.0
        var n = from
        while (n <= to) {
            val y = f(n) - c
            val t = s + y
            c = (t - s) - y
            s = t
            n += 1.0
        }
        return s
    }

    /** Π f(n) for whole n from a to b. */
    fun prod(f: (Double) -> Double, a: Double, b: Double): Double {
        val from = ceil(a)
        val to = if (b.isInfinite()) from + 1_000_000 else floor(b)
        if (to - from > 2_000_000) throw CalcError("Too many terms")
        var p = 1.0
        var n = from
        while (n <= to) {
            val t = f(n)
            p *= t
            if (p == 0.0 || p.isInfinite() || p.isNaN()) return p
            if (b.isInfinite() && abs(t - 1) < 1e-16) return p
            n += 1.0
        }
        return p
    }

    /** Brent's method: a root of f between a and b (f(a), f(b) must have opposite signs). */
    fun brent(f: (Double) -> Double, a0: Double, b0: Double, fa0: Double = f(a0), fb0: Double = f(b0)): Double {
        var a = a0
        var b = b0
        var fa = fa0
        var fb = fb0
        if (fa == 0.0) return a
        if (fb == 0.0) return b
        if (fa * fb > 0) throw CalcError("No sign change between ${Show.num(a)} and ${Show.num(b)}")
        var c = b
        var fc = fb
        var d = b - a
        var e = d
        for (iter in 0 until 200) {
            if ((fb > 0 && fc > 0) || (fb < 0 && fc < 0)) {
                c = a; fc = fa; d = b - a; e = d
            }
            if (abs(fc) < abs(fb)) {
                a = b; b = c; c = a
                fa = fb; fb = fc; fc = fa
            }
            val tol = 2 * 1e-16 * abs(b) + 1e-15
            val xm = 0.5 * (c - b)
            if (abs(xm) <= tol || fb == 0.0) return b
            if (abs(e) >= tol && abs(fa) > abs(fb)) {
                val s = fb / fa
                var p: Double
                var q: Double
                if (a == c) {
                    p = 2 * xm * s
                    q = 1 - s
                } else {
                    val qq = fa / fc
                    val r = fb / fc
                    p = s * (2 * xm * qq * (qq - r) - (b - a) * (r - 1))
                    q = (qq - 1) * (r - 1) * (s - 1)
                }
                if (p > 0) q = -q
                p = abs(p)
                val min1 = 3 * xm * q - abs(tol * q)
                val min2 = abs(e * q)
                if (2 * p < minOf(min1, min2)) {
                    e = d
                    d = p / q
                } else {
                    d = xm; e = d
                }
            } else {
                d = xm; e = d
            }
            a = b
            fa = fb
            b += if (abs(d) > tol) d else if (xm > 0) tol else -tol
            fb = f(b)
        }
        return b
    }

    /** Every real root of f in [lo, hi] (sign changes and touching roots like x² at 0). */
    fun allRoots(f: (Double) -> Double, lo: Double, hi: Double, samples: Int = 4000): List<Double> {
        val out = ArrayList<Double>()
        val xs = DoubleArray(samples + 1) { lo + (hi - lo) * it / samples }
        val ys = DoubleArray(samples + 1) { f(xs[it]) }
        val finite = ys.filter { !it.isNaN() && !it.isInfinite() }
        val scale = max(1e-300, finite.maxOfOrNull { abs(it) } ?: 1.0)
        fun add(r: Double) {
            if (r.isNaN()) return
            val fr = f(r)
            if (fr.isNaN() || abs(fr) > 1e-7 * max(1.0, scale)) return   // a pole (like tan), not a root
            if (out.none { abs(it - r) < 1e-7 * (1 + abs(r)) }) out.add(r)
        }
        for (i in 0 until samples) {
            val y0 = ys[i]
            val y1 = ys[i + 1]
            if (y0.isNaN() || y1.isNaN() || y0.isInfinite() || y1.isInfinite()) continue
            if (y0 == 0.0) { add(xs[i]); continue }
            if (y0 * y1 < 0) add(brent(f, xs[i], xs[i + 1], y0, y1))
            // touching root: |f| has a small dip between samples
            if (i > 0 && !ys[i - 1].isNaN()) {
                val a = abs(ys[i - 1]); val b = abs(y0); val c = abs(y1)
                if (b <= a && b <= c && b < 1e-3 * max(1.0, scale) && ys[i - 1] * y1 > 0) {
                    val m = goldenMin({ x -> abs(f(x)) }, xs[i - 1], xs[i + 1])
                    if (abs(f(m)) < 1e-12 * max(1.0, scale)) add(m)
                }
            }
        }
        if (ys[samples] == 0.0) add(xs[samples])
        out.sort()
        return out.map { clean(it) }
    }

    fun goldenMin(f: (Double) -> Double, a0: Double, b0: Double): Double {
        var a = a0
        var b = b0
        val gr = (sqrt(5.0) - 1) / 2
        var c = b - gr * (b - a)
        var d = a + gr * (b - a)
        var fc = f(c)
        var fd = f(d)
        repeat(120) {
            if (fc < fd) { b = d; d = c; fd = fc; c = b - gr * (b - a); fc = f(c) }
            else { a = c; c = d; fc = fd; d = a + gr * (b - a); fd = f(d) }
        }
        return 0.5 * (a + b)
    }

    /** A root of f near [guess]: Newton first, then a widening search for a sign change. */
    fun solveNear(f: (Double) -> Double, guess: Double): Double {
        var x = guess
        for (i in 0 until 60) {
            val fx = f(x)
            if (fx == 0.0) return x
            val h = 1e-7 * max(1.0, abs(x))
            val d = (f(x + h) - f(x - h)) / (2 * h)
            if (d == 0.0 || d.isNaN() || fx.isNaN()) break
            val nx = x - fx / d
            if (abs(nx - x) < 1e-13 * max(1.0, abs(x))) {
                if (abs(f(nx)) < 1e-9 * max(1.0, abs(fx))) return clean(nx)
                break
            }
            x = nx
            if (x.isNaN() || x.isInfinite()) break
        }
        // widen around the guess until the sign changes
        var step = 0.1 * max(1.0, abs(guess))
        val f0 = f(guess)
        for (k in 0 until 80) {
            for (dir in intArrayOf(1, -1)) {
                val b = guess + dir * step
                val fb = f(b)
                if (!f0.isNaN() && !fb.isNaN() && f0 * fb <= 0) {
                    val r = brent(f, minOf(guess, b), maxOf(guess, b))
                    if (abs(f(r)) < 1e-6 * max(1.0, abs(f0))) return clean(r)
                }
            }
            step *= 1.6
        }
        throw CalcError("No solution found near ${Show.num(guess)}")
    }

    /** dy/dx = f(x, y) with y(x0) = y0, classic Runge–Kutta. Returns the points. */
    fun rk4(f: (Double, Double) -> Double, x0: Double, y0: Double, x1: Double, steps: Int): List<Pair<Double, Double>> {
        val n = steps.coerceIn(1, 1_000_000)
        val h = (x1 - x0) / n
        var x = x0
        var y = y0
        val out = ArrayList<Pair<Double, Double>>()
        out.add(x to y)
        for (i in 0 until n) {
            val k1 = f(x, y)
            val k2 = f(x + h / 2, y + h * k1 / 2)
            val k3 = f(x + h / 2, y + h * k2 / 2)
            val k4 = f(x + h, y + h * k3)
            y += h * (k1 + 2 * k2 + 2 * k3 + k4) / 6
            x = x0 + h * (i + 1)
            out.add(x to y)
            if (y.isNaN() || y.isInfinite()) throw CalcError("The solution blows up near x = ${Show.num(x, 6)}")
        }
        return out
    }
}

/** Exact (symbolic) derivatives, with tidy-up rules. */
object Sym {
    private val ZERO = Node.Num(0.0)
    private val ONE = Node.Num(1.0)
    private fun num(v: Double) = Node.Num(v)
    private fun bin(op: Char, a: Node, b: Node) = Node.Bin(op, a, b)
    private fun call(name: String, a: Node) = Node.Call(name, listOf(a))
    private fun neg(a: Node) = Node.Un('-', a)

    fun has(n: Node, v: String): Boolean = when (n) {
        is Node.Num -> false
        is Node.Var -> n.name == v
        is Node.Un -> has(n.a, v)
        is Node.Bin -> has(n.a, v) || has(n.b, v)
        is Node.Call -> n.args.any { has(it, v) }
    }

    /** d/dv of n, tidied. Throws CalcError for things without an exact rule. */
    fun diff(n: Node, v: String): Node = simplify(d(n, v))

    private fun d(n: Node, v: String): Node {
        if (!has(n, v)) return ZERO
        return when (n) {
            is Node.Num -> ZERO
            is Node.Var -> ONE
            is Node.Un -> when (n.op) {
                '-' -> neg(d(n.a, v))
                '%' -> bin('/', d(n.a, v), num(100.0))
                else -> throw CalcError("No exact derivative for '${n.op}'")
            }
            is Node.Bin -> {
                val a = n.a
                val b = n.b
                when (n.op) {
                    '+' -> bin('+', d(a, v), d(b, v))
                    '-' -> bin('-', d(a, v), d(b, v))
                    '*' -> bin('+', bin('*', d(a, v), b), bin('*', a, d(b, v)))
                    '/' -> if (!has(b, v)) bin('/', d(a, v), b)
                    else bin('/', bin('-', bin('*', d(a, v), b), bin('*', a, d(b, v))), bin('^', b, num(2.0)))
                    '^' -> when {
                        !has(b, v) -> bin('*', bin('*', b, bin('^', a, bin('-', b, ONE))), d(a, v))
                        !has(a, v) -> bin('*', bin('*', n, call("ln", a)), d(b, v))
                        else -> bin('*', n, bin('+', bin('*', d(b, v), call("ln", a)), bin('/', bin('*', b, d(a, v)), a)))
                    }
                    else -> throw CalcError("No exact derivative for '${n.op}'")
                }
            }
            is Node.Call -> callD(n, v)
        }
    }

    private fun callD(n: Node.Call, v: String): Node {
        if (n.name == "root" && n.args.size == 2) return d(bin('^', n.args[0], bin('/', ONE, n.args[1])), v)
        if (n.name == "log" && n.args.size == 2) return d(bin('/', call("ln", n.args[0]), call("ln", n.args[1])), v)
        if (n.args.size != 1) throw CalcError("No exact derivative for ${n.name}")
        val u = n.args[0]
        val two = num(2.0)
        val outer: Node = when (n.name) {
            "sin" -> call("cos", u)
            "cos" -> neg(call("sin", u))
            "tan" -> bin('/', ONE, bin('^', call("cos", u), two))
            "cot" -> neg(bin('/', ONE, bin('^', call("sin", u), two)))
            "sec" -> bin('*', call("sec", u), call("tan", u))
            "csc" -> neg(bin('*', call("csc", u), call("cot", u)))
            "asin" -> bin('/', ONE, call("sqrt", bin('-', ONE, bin('^', u, two))))
            "acos" -> neg(bin('/', ONE, call("sqrt", bin('-', ONE, bin('^', u, two)))))
            "atan" -> bin('/', ONE, bin('+', ONE, bin('^', u, two)))
            "acot" -> neg(bin('/', ONE, bin('+', ONE, bin('^', u, two))))
            "sinh" -> call("cosh", u)
            "cosh" -> call("sinh", u)
            "tanh" -> bin('/', ONE, bin('^', call("cosh", u), two))
            "asinh" -> bin('/', ONE, call("sqrt", bin('+', bin('^', u, two), ONE)))
            "acosh" -> bin('/', ONE, call("sqrt", bin('-', bin('^', u, two), ONE)))
            "atanh" -> bin('/', ONE, bin('-', ONE, bin('^', u, two)))
            "ln" -> bin('/', ONE, u)
            "log", "log10" -> bin('/', ONE, bin('*', u, call("ln", num(10.0))))
            "log2" -> bin('/', ONE, bin('*', u, call("ln", two)))
            "exp" -> call("exp", u)
            "sqrt" -> bin('/', ONE, bin('*', two, call("sqrt", u)))
            "cbrt" -> bin('/', ONE, bin('*', num(3.0), bin('^', call("cbrt", u), two)))
            "abs" -> bin('/', u, call("abs", u))
            else -> throw CalcError("No exact derivative for ${n.name}")
        }
        return bin('*', outer, d(u, v))
    }

    private fun isNum(n: Node, v: Double) = n is Node.Num && n.v == v

    /** Short decimals only, so 1/3 stays as a fraction. */
    private fun nice(v: Double) = !v.isNaN() && !v.isInfinite() && Show.num(v).length <= 9

    fun simplify(n: Node): Node = when (n) {
        is Node.Num, is Node.Var -> n
        is Node.Un -> {
            val a = simplify(n.a)
            if (n.op == '-') when {
                a is Node.Num -> num(-a.v)
                a is Node.Un && a.op == '-' -> a.a
                else -> neg(a)
            } else Node.Un(n.op, a)
        }
        is Node.Call -> {
            val args = n.args.map { simplify(it) }
            val c = Node.Call(n.name, args)
            if (args.all { it is Node.Num } && n.name in setOf("sin", "cos", "tan", "exp", "ln", "sqrt", "abs", "cbrt")) {
                // fold only when the result is a whole number: cos(0) → 1, sqrt(4) → 2, ln(10) stays
                val r = try { Eval().eval(c) } catch (_: Exception) { Double.NaN }
                if (!r.isNaN() && r == round(r)) num(r) else c
            } else c
        }
        is Node.Bin -> bin2(n.op, simplify(n.a), simplify(n.b))
    }

    private fun bin2(op: Char, a: Node, b: Node): Node {
        if (a is Node.Num && b is Node.Num) {
            val r = when (op) {
                '+' -> a.v + b.v
                '-' -> a.v - b.v
                '*' -> a.v * b.v
                '/' -> if (b.v != 0.0) a.v / b.v else Double.NaN
                else -> a.v.pow(b.v)
            }
            if (nice(r)) return num(r)
            return bin(op, a, b)
        }
        when (op) {
            '+' -> {
                if (isNum(a, 0.0)) return b
                if (isNum(b, 0.0)) return a
                if (b is Node.Un && b.op == '-') return bin2('-', a, b.a)
                if (b is Node.Num && b.v < 0) return bin('-', a, num(-b.v))
                if (a == b) return bin2('*', num(2.0), a)
            }
            '-' -> {
                if (isNum(b, 0.0)) return a
                if (isNum(a, 0.0)) return simplify(neg(b))
                if (a == b) return ZERO
                if (b is Node.Un && b.op == '-') return bin2('+', a, b.a)
                if (b is Node.Num && b.v < 0) return bin('+', a, num(-b.v))
            }
            '*' -> {
                if (isNum(a, 0.0) || isNum(b, 0.0)) return ZERO
                if (isNum(a, 1.0)) return b
                if (isNum(b, 1.0)) return a
                if (isNum(a, -1.0)) return simplify(neg(b))
                if (isNum(b, -1.0)) return simplify(neg(a))
                if (b is Node.Num) return bin2('*', b, a)           // numbers first: x·3 → 3x
                if (a is Node.Un && a.op == '-') return simplify(neg(bin2('*', a.a, b)))
                if (b is Node.Un && b.op == '-') return simplify(neg(bin2('*', a, b.a)))
                if (a is Node.Num && b is Node.Bin && b.op == '*' && b.a is Node.Num) {
                    val r = a.v * (b.a as Node.Num).v
                    if (nice(r)) return bin2('*', num(r), b.b)
                }
                if (a is Node.Num && b is Node.Bin && b.op == '/' && b.a is Node.Num) {
                    val r = a.v * (b.a as Node.Num).v
                    if (nice(r)) return bin2('/', num(r), b.b)
                }
                if (a == b) return bin('^', a, num(2.0))
                if (b is Node.Bin && b.op == '^' && b.a == a && b.b is Node.Num) return bin('^', a, num((b.b as Node.Num).v + 1))
                if (a is Node.Bin && a.op == '^' && a.a == b && a.b is Node.Num) return bin('^', b, num((a.b as Node.Num).v + 1))
                if (b is Node.Bin && b.op == '/' && isNum(b.a, 1.0)) return bin2('/', a, b.b)   // a·(1/b) → a/b
                if (a is Node.Bin && a.op == '/' && isNum(a.a, 1.0)) return bin2('/', b, a.b)
            }
            '/' -> {
                if (isNum(a, 0.0)) return ZERO
                if (isNum(b, 1.0)) return a
                if (a == b) return ONE
                if (b is Node.Num && a is Node.Bin && a.op == '*' && a.a is Node.Num) {
                    val r = (a.a as Node.Num).v / b.v
                    if (nice(r)) return bin2('*', num(r), a.b)
                }
                if (a is Node.Un && a.op == '-') return simplify(neg(bin2('/', a.a, b)))
            }
            '^' -> {
                if (isNum(b, 0.0)) return ONE
                if (isNum(b, 1.0)) return a
                if (isNum(a, 1.0)) return ONE
                if (a is Node.Bin && a.op == '^' && a.b is Node.Num && b is Node.Num) {
                    val r = (a.b as Node.Num).v * b.v
                    if (nice(r)) return bin2('^', a.a, num(r))
                }
            }
        }
        return bin(op, a, b)
    }

    /** Taylor polynomial of f around a, up to x^order. Returns (coefficients, text). */
    fun taylor(ev: Eval, f: Node, v: String, a: Double, order: Int): Pair<List<Double>, String> {
        val coefs = ArrayList<Double>()
        var d = f
        var fact = 1.0
        for (k in 0..order) {
            if (k > 0) fact *= k
            val value = ev.withVar(v, d) { g -> g(a) }
            val c = value / fact
            coefs.add(if (abs(c) < 1e-13) 0.0 else c)
            if (k < order) d = diff(d, v)
        }
        val base = when {
            a == 0.0 -> v
            a > 0 -> "($v − ${Show.num(a)})"
            else -> "($v + ${Show.num(-a)})"
        }
        val sb = StringBuilder()
        for ((k, c) in coefs.withIndex()) {
            if (abs(c) < 1e-13) continue
            val mag = abs(c)
            val sign = if (c < 0) " − " else if (sb.isEmpty()) "" else " + "
            if (sb.isEmpty() && c < 0) sb.append("−") else sb.append(sign)
            val cs = Show.num(mag, 10)
            val term = when (k) {
                0 -> cs
                1 -> (if (mag == 1.0) "" else cs) + base
                else -> (if (mag == 1.0) "" else cs) + base + (Show.sup(k.toString()) ?: "^$k")
            }
            sb.append(term)
        }
        if (sb.isEmpty()) sb.append("0")
        return coefs to sb.toString()
    }
}
