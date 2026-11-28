package com.yogi.calc

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.math.truncate

/** A function the user defined, like f(x) = x^2 + 1 */
class UserFn(val params: List<String>, val body: Node, val text: String)

/**
 * Works out a [Node]. [deg]: trig functions take and give degrees.
 * Domain problems (sqrt(-1), ln(0)…) give NaN; the caller turns a final NaN into "Math error".
 */
class Eval(var deg: Boolean = false) {
    val vars = HashMap<String, Double>()
    val fns = HashMap<String, UserFn>()
    private var depth = 0

    fun knownNames(): Set<String> = vars.keys + fns.keys

    fun parse(s: String): Node = Parser.parse(s, vars.keys + setOf("Ans"), fns.keys)

    fun evalText(s: String): Double = eval(parse(s))

    fun eval(n: Node): Double = when (n) {
        is Node.Num -> n.v
        is Node.Var -> vars[n.name] ?: Names.CONSTS[n.name] ?: throw CalcError(unknownMsg(n.name))
        is Node.Un -> {
            val a = eval(n.a)
            when (n.op) {
                '-' -> -a
                '%' -> a / 100.0
                '!' -> factorial(a)
                '°' -> if (deg) a else a * PI / 180.0
                else -> throw CalcError("Unknown sign ${n.op}")
            }
        }
        is Node.Bin -> {
            val a = eval(n.a)
            val b = eval(n.b)
            when (n.op) {
                '+' -> a + b
                '-' -> a - b
                '*' -> a * b
                '/' -> if (b == 0.0) (if (a == 0.0) Double.NaN else throw CalcError("Can't divide by zero")) else a / b
                '^' -> power(a, b)
                else -> throw CalcError("Unknown sign ${n.op}")
            }
        }
        is Node.Call -> call(n)
    }

    private fun unknownMsg(name: String): String =
        if (name.length == 1) "'$name' has no value. Give it one with  $name = 5" else "Unknown name '$name'"

    // ------------------------------------------------------------ helpers

    private fun toRad(x: Double) = if (deg) x * PI / 180.0 else x
    private fun fromRad(x: Double) = if (deg) x * 180.0 / PI else x
    private fun snap(v: Double) = if (abs(v) < 1e-15) 0.0 else v

    private fun trig(name: String, x: Double): Double {
        // exact answers at the special angles a Casio gets right (sin 180° = 0, tan 90° = error)
        if (deg) {
            val r = ((x % 360.0) + 360.0) % 360.0
            when (name) {
                "sin" -> when (r) { 0.0, 180.0 -> return 0.0; 90.0 -> return 1.0; 270.0 -> return -1.0; 30.0, 150.0 -> return 0.5; 210.0, 330.0 -> return -0.5 }
                "cos" -> when (r) { 90.0, 270.0 -> return 0.0; 0.0 -> return 1.0; 180.0 -> return -1.0; 60.0, 300.0 -> return 0.5; 120.0, 240.0 -> return -0.5 }
                "tan" -> when (r) { 90.0, 270.0 -> return Double.NaN; 0.0, 180.0 -> return 0.0; 45.0, 225.0 -> return 1.0; 135.0, 315.0 -> return -1.0 }
            }
        }
        val a = toRad(x)
        return snap(
            when (name) {
                "sin" -> sin(a)
                "cos" -> cos(a)
                else -> tan(a)
            }
        )
    }

    private fun power(a: Double, b: Double): Double {
        if (a < 0 && b != floor(b)) {
            // odd roots of negatives: (-8)^(1/3) = -2
            val inv = 1.0 / b
            if (abs(inv - round(inv)) < 1e-9 && round(inv).toLong() % 2L != 0L) return -((-a).pow(b))
            return Double.NaN
        }
        return a.pow(b)
    }

    private fun args1(n: Node.Call): Double {
        if (n.args.size != 1) throw CalcError("${n.name} takes 1 value")
        return eval(n.args[0])
    }

    private fun need(n: Node.Call, k: Int) {
        if (n.args.size != k) throw CalcError("${n.name} takes $k values")
    }

    private fun call(n: Node.Call): Double {
        fns[n.name]?.let { return userCall(it, n) }
        if (n.name in Names.SPECIAL) return special(n)
        val name = n.name
        return when (name) {
            "sin", "cos", "tan" -> trig(name, args1(n))
            "cot" -> 1.0 / trig("tan", args1(n))
            "sec" -> 1.0 / trig("cos", args1(n))
            "csc" -> 1.0 / trig("sin", args1(n))
            "asin" -> fromRad(asin(args1(n)))
            "acos" -> fromRad(acos(args1(n)))
            "atan" -> fromRad(atan(args1(n)))
            "acot" -> { val v = args1(n); fromRad(if (v == 0.0) PI / 2 else atan(1.0 / v)) }
            "atan2" -> { need(n, 2); fromRad(atan2(eval(n.args[0]), eval(n.args[1]))) }
            "sinh" -> sinh(args1(n))
            "cosh" -> cosh(args1(n))
            "tanh" -> tanh(args1(n))
            "asinh" -> { val x = args1(n); ln(x + sqrt(x * x + 1)) }
            "acosh" -> { val x = args1(n); ln(x + sqrt(x * x - 1)) }
            "atanh" -> { val x = args1(n); 0.5 * ln((1 + x) / (1 - x)) }
            "ln" -> args1(n).let { if (it == 0.0) Double.NEGATIVE_INFINITY else ln(it) }
            "log" -> when (n.args.size) {
                1 -> log10(eval(n.args[0]))
                2 -> ln(eval(n.args[0])) / ln(eval(n.args[1]))
                else -> throw CalcError("log takes 1 or 2 values: log(x) or log(x, base)")
            }
            "log10" -> log10(args1(n))
            "log2" -> log2(args1(n))
            "exp" -> exp(args1(n))
            "sqrt" -> sqrt(args1(n))
            "cbrt" -> cbrt(args1(n))
            "root" -> { need(n, 2); power(eval(n.args[0]), 1.0 / eval(n.args[1])) }
            "abs" -> abs(args1(n))
            "floor" -> floor(args1(n))
            "ceil" -> ceil(args1(n))
            "trunc" -> truncate(args1(n))
            "frac" -> { val x = args1(n); x - truncate(x) }
            "round" -> if (n.args.size == 2) {
                val k = 10.0.pow(eval(n.args[1]))
                round(eval(n.args[0]) * k) / k
            } else round(args1(n))
            "sign" -> Math.signum(args1(n))
            "gamma" -> gamma(args1(n))
            "beta" -> { need(n, 2); val a = eval(n.args[0]); val b = eval(n.args[1]); gamma(a) * gamma(b) / gamma(a + b) }
            "fact" -> factorial(args1(n))
            "nCr" -> { need(n, 2); nCr(eval(n.args[0]), eval(n.args[1])) }
            "nPr" -> { need(n, 2); nPr(eval(n.args[0]), eval(n.args[1])) }
            "gcd" -> n.args.map { eval(it) }.reduceOrNull { a, b -> gcd(a, b) } ?: throw CalcError("gcd needs values")
            "lcm" -> n.args.map { eval(it) }.reduceOrNull { a, b -> val g = gcd(a, b); if (g == 0.0) 0.0 else abs(a * b) / g }
                ?: throw CalcError("lcm needs values")
            "min" -> n.args.map { eval(it) }.minOrNull() ?: throw CalcError("min needs values")
            "max" -> n.args.map { eval(it) }.maxOrNull() ?: throw CalcError("max needs values")
            "mean", "avg" -> n.args.map { eval(it) }.let { if (it.isEmpty()) throw CalcError("mean needs values") else it.average() }
            "mod" -> { need(n, 2); val a = eval(n.args[0]); val b = eval(n.args[1]); if (b == 0.0) Double.NaN else a - b * floor(a / b) }
            "hypot" -> sqrt(n.args.sumOf { val v = eval(it); v * v })
            "deg" -> args1(n) * 180.0 / PI
            "rad" -> args1(n) * PI / 180.0
            "rand" -> Math.random()
            "randint" -> { need(n, 2); val a = ceil(eval(n.args[0])); val b = floor(eval(n.args[1])); a + floor(Math.random() * (b - a + 1)) }
            "erf" -> erf(args1(n))
            "ncdf" -> when (n.args.size) {
                1 -> 0.5 * (1 + erf(eval(n.args[0]) / sqrt(2.0)))
                3 -> 0.5 * (1 + erf((eval(n.args[0]) - eval(n.args[1])) / (eval(n.args[2]) * sqrt(2.0))))
                else -> throw CalcError("ncdf(x) or ncdf(x, mean, sd)")
            }
            "if" -> { need(n, 3); if (eval(n.args[0]) != 0.0) eval(n.args[1]) else eval(n.args[2]) }
            else -> throw CalcError("Unknown function $name")
        }
    }

    private fun userCall(f: UserFn, n: Node.Call): Double {
        if (n.args.size != f.params.size) throw CalcError("${n.name} takes ${f.params.size} value(s)")
        if (depth > 200) throw CalcError("${n.name} calls itself too deeply")
        val values = n.args.map { eval(it) }
        val saved = f.params.map { it to vars[it] }
        f.params.forEachIndexed { i, p -> vars[p] = values[i] }
        depth++
        try {
            return eval(f.body)
        } finally {
            depth--
            for ((p, old) in saved) if (old == null) vars.remove(p) else vars[p] = old
        }
    }

    /** A function of one variable, for the calculus tools. Restore with the returned function. */
    fun <T> withVar(name: String, body: Node, use: ((Double) -> Double) -> T): T {
        val had = vars.containsKey(name)
        val old = vars[name]
        try {
            return use { x ->
                vars[name] = x
                eval(body)
            }
        } finally {
            if (had && old != null) vars[name] = old else vars.remove(name)
        }
    }

    private fun special(n: Node.Call): Double {
        val v = specialVar(n)
        val rest = if (hasVarArg(n)) n.args.drop(2) else n.args.drop(1)
        val body = n.args.firstOrNull() ?: throw CalcError("${n.name} needs a formula")
        // the special tools work in radians: d/dx sin(x) = cos(x)
        val wasDeg = deg
        val limits = rest.map { eval(it) }
        deg = false
        try {
            return withVar(v, body) { f ->
                when (n.name) {
                    "int" -> {
                        if (limits.size != 2) throw CalcError("int(formula, from, to)  e.g. int(x^2, 0, 1)")
                        Calculus.integrate(f, limits[0], limits[1]).value
                    }
                    "der" -> {
                        if (limits.size != 1) throw CalcError("der(formula, at)  e.g. der(x^3, 2)")
                        Calculus.clean(Calculus.derivative(f, limits[0]))
                    }
                    "der2" -> {
                        if (limits.size != 1) throw CalcError("der2(formula, at)")
                        Calculus.clean(Calculus.derivative2(f, limits[0]))
                    }
                    "lim" -> {
                        if (limits.size != 1) throw CalcError("lim(formula, to)  e.g. lim(sin(x)/x, 0)")
                        Calculus.clean(Calculus.limit(f, limits[0]))
                    }
                    "sum" -> {
                        if (limits.size != 2) throw CalcError("sum(formula, from, to)  e.g. sum(n^2, 1, 10)")
                        Calculus.sum(f, limits[0], limits[1])
                    }
                    "prod" -> {
                        if (limits.size != 2) throw CalcError("prod(formula, from, to)")
                        Calculus.prod(f, limits[0], limits[1])
                    }
                    "solve" -> Calculus.solveNear(f, limits.firstOrNull() ?: 1.0)
                    else -> throw CalcError("Unknown ${n.name}")
                }
            }
        } finally {
            deg = wasDeg
        }
    }

    companion object {
        fun factorial(a: Double): Double {
            if (a == floor(a)) {
                if (a < 0) return Double.NaN
                if (a > 170) return Double.POSITIVE_INFINITY
                var r = 1.0
                var i = 2
                while (i <= a) { r *= i; i++ }
                return r
            }
            return gamma(a + 1)
        }

        private val LANCZOS = doubleArrayOf(
            0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6,
            1.5056327351493116e-7
        )

        fun gamma(x: Double): Double {
            if (x == floor(x)) {
                if (x <= 0) return Double.NaN
                if (x <= 171) return factorial(x - 1)
                return Double.POSITIVE_INFINITY
            }
            if (x < 0.5) return PI / (sin(PI * x) * gamma(1 - x))
            val xx = x - 1
            var a = LANCZOS[0]
            val t = xx + 7.5
            for (i in 1 until 9) a += LANCZOS[i] / (xx + i)
            return sqrt(2 * PI) * t.pow(xx + 0.5) * exp(-t) * a
        }

        fun nCr(n: Double, r: Double): Double {
            if (n == floor(n) && r == floor(r)) {
                if (r < 0 || r > n || n < 0) return 0.0
                val k = if (r > n - r) n - r else r
                var res = 1.0
                var i = 1
                while (i <= k) { res = res * (n - k + i) / i; i++ }
                return round(res)
            }
            return gamma(n + 1) / (gamma(r + 1) * gamma(n - r + 1))
        }

        fun nPr(n: Double, r: Double): Double {
            if (n == floor(n) && r == floor(r)) {
                if (r < 0 || r > n || n < 0) return 0.0
                var res = 1.0
                var i = 0
                while (i < r) { res *= (n - i); i++ }
                return res
            }
            return gamma(n + 1) / gamma(n - r + 1)
        }

        fun gcd(a0: Double, b0: Double): Double {
            if (a0 != floor(a0) || b0 != floor(b0)) throw CalcError("gcd needs whole numbers")
            var a = abs(a0).toLong()
            var b = abs(b0).toLong()
            while (b != 0L) { val t = a % b; a = b; b = t }
            return a.toDouble()
        }

        /** Error function, accurate to about 1e-14. */
        fun erf(x: Double): Double {
            if (x < 0) return -erf(-x)
            if (x < 3.0) {
                // Taylor series
                var sum = x
                var term = x
                val x2 = x * x
                var k = 0
                while (k < 200) {
                    k++
                    term *= -x2 / k
                    val add = term / (2 * k + 1)
                    sum += add
                    if (abs(add) < 1e-17 * abs(sum)) break
                }
                return 2 / sqrt(PI) * sum
            }
            if (x > 6.0) return 1.0
            // continued fraction for erfc
            var t = x
            for (k in 60 downTo 1) t = x + (k / 2.0) / t
            return 1.0 - exp(-x * x) / sqrt(PI) / t
        }
    }
}
