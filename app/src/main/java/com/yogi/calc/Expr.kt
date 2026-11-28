package com.yogi.calc

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** A problem with what the user typed, or a sum that has no answer. The message is shown as is. */
class CalcError(msg: String) : Exception(msg)

/** A parsed formula. */
sealed class Node {
    data class Num(val v: Double) : Node()
    data class Var(val name: String) : Node()
    /** '-' negate, '!' factorial, '%' percent, '°' degrees */
    data class Un(val op: Char, val a: Node) : Node()
    /** '+' '-' '*' '/' '^' */
    data class Bin(val op: Char, val a: Node, val b: Node) : Node()
    data class Call(val name: String, val args: List<Node>) : Node()
}

/** Names the parser understands. */
object Names {
    val FUNCS = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc", "asin", "acos", "atan", "acot", "atan2",
        "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log", "log2", "log10", "exp", "sqrt", "cbrt", "root", "abs", "floor", "ceil", "round", "trunc",
        "sign", "gamma", "fact", "nCr", "nPr", "gcd", "lcm", "min", "max", "mod", "rand", "randint", "hypot",
        "deg", "rad", "mean", "avg", "erf", "ncdf", "frac", "sum", "prod", "int", "der", "der2", "lim", "solve",
        "if", "beta"
    )
    /** functions whose first argument is a formula, worked out for many values of a variable */
    val SPECIAL = setOf("int", "der", "der2", "lim", "sum", "prod", "solve")
    val CONSTS = mapOf(
        "pi" to Math.PI, "e" to Math.E, "phi" to (1 + Math.sqrt(5.0)) / 2, "inf" to Double.POSITIVE_INFINITY,
        "g0" to 9.80665, "c0" to 299792458.0, "tau" to 2 * Math.PI
    )
}

/**
 * Turns text into a [Node]. Understands the calculator's own symbols (× ÷ − √ π ² ³ ∞ °) and
 * implicit multiplication such as 2x, 3(x+1), 2πr, x sin x.
 * [known] are variable names the parser should treat as whole words (Ans, user variables, PSO names…).
 */
class Parser(text: String, private val known: Set<String> = emptySet(), private val userFns: Set<String> = emptySet()) {

    private data class Tok(val kind: Char, val text: String, val num: Double = 0.0)
    // kinds: 'n' number, 'i' identifier, 'o' operator/punct

    private val toks = ArrayList<Tok>()
    private var p = 0

    init {
        tokenize(normalize(text))
    }

    private fun normalize(s: String): String = s
        .replace('×', '*').replace('÷', '/').replace('−', '-').replace('·', '*').replace('–', '-')
        .replace("π", " pi ").replace("∞", " inf ").replace("τ", " tau ").replace("φ", " phi ")
        .replace("²", "^2").replace("³", "^3").replace("⁻¹", "^(-1)").replace("√", "√")
        .replace("**", "^").replace("ln(", "ln(")

    private fun tokenize(s: String) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    val st = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    // scientific notation uses a capital E: 1.5E-3 (a small e is Euler's number)
                    if (i < s.length && s[i] == 'E') {
                        var j = i + 1
                        if (j < s.length && (s[j] == '-' || s[j] == '+')) j++
                        if (j < s.length && s[j].isDigit()) {
                            i = j
                            while (i < s.length && s[i].isDigit()) i++
                        }
                    }
                    val t = s.substring(st, i)
                    val v = t.toDoubleOrNull() ?: throw CalcError("Bad number: $t")
                    toks.add(Tok('n', t, v))
                }
                c.isLetter() || c == '_' -> {
                    val st = i
                    while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    for (part in split(s.substring(st, i))) toks.add(Tok('i', part))
                }
                c in "+-*/^(),!%|=<>°√;[]" -> {
                    toks.add(Tok('o', if (c == ';') "," else if (c == '[') "(" else if (c == ']') ")" else c.toString()))
                    i++
                }
                else -> throw CalcError("I don't understand '$c'")
            }
        }
    }

    private fun isKnown(w: String) =
        w in Names.FUNCS || w in Names.CONSTS || w in known || w in userFns || w == "Ans" || w == "x" || w == "y"

    /** "xsin" → x, sin ;  "ab" (unknown) → a, b ;  "speed" (known) → speed */
    private fun split(w: String): List<String> {
        if (isKnown(w) || w.length == 1) return listOf(w)
        if (w.any { it.isDigit() } || w.contains('_')) return listOf(w)   // x1, a_2: always one name
        for (len in w.length - 1 downTo 1) {
            val head = w.substring(0, len)
            if (isKnown(head) && len < w.length) return listOf(head) + split(w.substring(len))
        }
        // unknown word: a name of its own (it may be a variable the caller fills in)
        return listOf(w)
    }

    private fun peek(): Tok? = toks.getOrNull(p)
    private fun isOp(s: String): Boolean = peek()?.let { it.kind == 'o' && it.text == s } ?: false
    private fun expect(s: String) {
        if (!isOp(s)) throw CalcError(if (peek() == null) "Missing '$s'" else "Expected '$s' near '${peek()!!.text}'")
        p++
    }

    fun parse(): Node {
        if (toks.isEmpty()) throw CalcError("Empty")
        val n = expr()
        if (p < toks.size) throw CalcError("Unexpected '${toks[p].text}'")
        return n
    }

    private fun expr(): Node {
        var a = term()
        while (true) {
            a = when {
                isOp("+") -> { p++; Node.Bin('+', a, term()) }
                isOp("-") -> { p++; Node.Bin('-', a, term()) }
                else -> return a
            }
        }
    }

    private fun startsPrimary(): Boolean {
        val t = peek() ?: return false
        return t.kind == 'n' || t.kind == 'i' || (t.kind == 'o' && (t.text == "(" || t.text == "√"))
    }

    private fun term(): Node {
        var a = unary()
        while (true) {
            a = when {
                isOp("*") -> { p++; Node.Bin('*', a, unary()) }
                isOp("/") -> { p++; Node.Bin('/', a, unary()) }
                startsPrimary() -> Node.Bin('*', a, power())   // implicit: 2x, 3(x+1)
                else -> return a
            }
        }
    }

    private fun unary(): Node = when {
        isOp("-") -> { p++; Node.Un('-', unary()) }
        isOp("+") -> { p++; unary() }
        else -> power()
    }

    private fun power(): Node {
        val base = postfix()
        if (isOp("^")) {
            p++
            return Node.Bin('^', base, unary())   // right-assoc, allows 2^-3
        }
        return base
    }

    private fun postfix(): Node {
        var a = primary()
        while (true) {
            a = when {
                isOp("!") -> { p++; Node.Un('!', a) }
                isOp("%") -> { p++; Node.Un('%', a) }
                isOp("°") -> { p++; Node.Un('°', a) }
                else -> return a
            }
        }
    }

    private fun primary(): Node {
        val t = peek() ?: throw CalcError("Formula ends too early")
        p++
        when (t.kind) {
            'n' -> return Node.Num(t.num)
            'i' -> {
                if (isOp("(") && (t.text in Names.FUNCS || t.text in userFns)) {
                    p++
                    val args = ArrayList<Node>()
                    if (!isOp(")")) {
                        args.add(expr())
                        while (isOp(",")) { p++; args.add(expr()) }
                    }
                    expect(")")
                    return Node.Call(t.text, args)
                }
                if (t.text in Names.FUNCS && t.text !in Names.SPECIAL && t.text !in known) {
                    // sin x, ln 2 : function without brackets takes the next power term
                    if (startsPrimary()) return Node.Call(t.text, listOf(power()))
                    throw CalcError("${t.text} needs a value, like ${t.text}(30)")
                }
                return Node.Var(t.text)
            }
            else -> when (t.text) {
                "(" -> {
                    val e = expr()
                    if (isOp(")")) p++   // forgive a missing last bracket
                    else if (peek() != null) throw CalcError("Expected ')'")
                    return e
                }
                "|" -> {
                    val e = expr()
                    expect("|")
                    return Node.Call("abs", listOf(e))
                }
                "√" -> return Node.Call("sqrt", listOf(postfix()))
                else -> throw CalcError("Unexpected '${t.text}'")
            }
        }
    }

    companion object {
        fun parse(s: String, known: Set<String> = emptySet(), userFns: Set<String> = emptySet()): Node =
            Parser(s, known, userFns).parse()
    }
}

// ---------------------------------------------------------------- printing

object Show {
    private fun prec(n: Node): Int = when (n) {
        is Node.Bin -> when (n.op) { '+', '-' -> 1; '*', '/' -> 2; else -> 4 }
        is Node.Un -> if (n.op == '-') 3 else 5
        is Node.Num -> if (n.v < 0) 3 else 6
        else -> 6
    }

    /** Plain text that the parser reads back, e.g. 2*x*cos(x^2) */
    fun text(n: Node): String = when (n) {
        is Node.Num -> num(n.v)
        is Node.Var -> n.name
        is Node.Un -> when (n.op) {
            '-' -> "-" + wrap(n.a, 3, false)
            else -> wrap(n.a, 5, false) + n.op
        }
        is Node.Bin -> {
            val pp = prec(n)
            val left = wrap(n.a, if (n.op == '^') pp + 1 else pp, false)
            val right = wrap(n.b, if (n.op == '^') pp else pp + 1, n.op == '^')
            when (n.op) {
                '+' -> "$left + $right"
                '-' -> "$left - $right"
                else -> "$left${n.op}$right"
            }
        }
        is Node.Call -> n.name + "(" + n.args.joinToString(", ") { text(it) } + ")"
    }

    private fun wrap(n: Node, need: Int, rightOfPow: Boolean): String {
        val s = text(n)
        val pn = prec(n)
        return if (pn < need && !(rightOfPow && pn == 3 && n is Node.Num)) "($s)" else s
    }

    private const val SUP = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    fun sup(s: String): String? {
        val sb = StringBuilder()
        for (c in s) sb.append(
            when (c) {
                in '0'..'9' -> SUP[c - '0']
                '-' -> '⁻'
                'n' -> 'ⁿ'
                'x' -> 'ˣ'
                else -> return null
            }
        )
        return sb.toString()
    }

    private const val SUB = "₀₁₂₃₄₅₆₇₈₉"

    fun sub(s: String): String? {
        val sb = StringBuilder()
        for (c in s) sb.append(
            when (c) {
                in '0'..'9' -> SUB[c - '0']
                '-' -> '₋'
                '.' -> '.'
                else -> return null
            }
        )
        return sb.toString()
    }

    /** Nicer text for reading: x² · √(x) · π · 2x */
    fun pretty(n: Node): String = when (n) {
        is Node.Num -> num(n.v)
        is Node.Var -> when (n.name) { "pi" -> "π"; "inf" -> "∞"; "tau" -> "τ"; "phi" -> "φ"; else -> n.name }
        is Node.Un -> when (n.op) {
            '-' -> "−" + pwrap(n.a, 3)
            else -> pwrap(n.a, 5) + n.op
        }
        is Node.Bin -> {
            val pp = prec(n)
            when (n.op) {
                '^' -> {
                    val base = pwrap(n.a, 5)
                    val ex = n.b
                    val small = if (ex is Node.Num || ex is Node.Var) sup(text(ex)) else null
                    if (small != null) base + small else base + "^(" + pretty(ex) + ")"
                }
                '+' -> pwrap(n.a, pp) + " + " + pwrap(n.b, pp + 1)
                '-' -> pwrap(n.a, pp) + " − " + pwrap(n.b, pp + 1)
                '/' -> pwrap(n.a, pp) + "/" + pwrap(n.b, pp + 1)
                else -> {
                    val l = pwrap(n.a, pp)
                    val r = pwrap(n.b, pp + 1)
                    // 2x, 3π, 2·sin(x) : skip the dot after a plain number when a letter follows
                    if (n.a is Node.Num && r.isNotEmpty() && (r[0].isLetter() || r[0] == '(' || r[0] == '√')) l + r
                    else "$l·$r"
                }
            }
        }
        is Node.Call -> when {
            n.name == "sqrt" && n.args.size == 1 -> "√" + pwrap(n.args[0], 6, true)
            n.name == "abs" && n.args.size == 1 -> "|" + pretty(n.args[0]) + "|"
            else -> n.name + "(" + n.args.joinToString(", ") { pretty(it) } + ")"
        }
    }

    private fun pwrap(n: Node, need: Int, always: Boolean = false): String {
        val s = pretty(n)
        val simple = n is Node.Var || (n is Node.Num && n.v >= 0) || n is Node.Call
        return if ((always && !simple) || prec(n) < need) "($s)" else s
    }

    /** Pretty version of text that may not parse yet: falls back to symbol swaps. */
    fun prettyText(s: String, known: Set<String> = emptySet()): String = try {
        if (s.isBlank()) "" else pretty(Parser.parse(s, known + setOf("t", "n", "z", "a", "b", "c")))
    } catch (_: Exception) {
        s.replace("*", "·").replace("pi", "π").replace("sqrt", "√").replace("-", "−")
    }

    /** 12 significant digits, no trailing zeros; scientific for very big or very small numbers. */
    fun num(v: Double, sig: Int = 12): String {
        if (v.isNaN()) return "undefined"
        if (v == Double.POSITIVE_INFINITY) return "∞"
        if (v == Double.NEGATIVE_INFINITY) return "-∞"
        if (v == 0.0) return "0"
        val a = abs(v)
        if (a >= 1e15 || a < 1e-9) {
            val s = String.format(Locale.US, "%." + (sig - 1) + "E", v)
            val parts = s.split("E")
            val mant = parts[0].trimEnd('0').trimEnd('.')
            val ex = parts[1].toInt()
            return "${mant}E$ex"
        }
        if (a == floor(a) && a < 1e15) return v.roundToLong().toString()
        val bd = java.math.BigDecimal(v).round(java.math.MathContext(sig))
        return bd.stripTrailingZeros().toPlainString()
    }

    /** Number with thousands commas for the big result line. */
    fun grouped(v: Double): String {
        val s = num(v)
        if (s.contains('E') || s.contains('∞') || s == "undefined") return s
        val neg = s.startsWith("-")
        val body = if (neg) s.substring(1) else s
        val dot = body.indexOf('.')
        val ip = if (dot >= 0) body.substring(0, dot) else body
        val fp = if (dot >= 0) body.substring(dot) else ""
        val sb = StringBuilder()
        for (i in ip.indices) {
            if (i > 0 && (ip.length - i) % 3 == 0) sb.append(',')
            sb.append(ip[i])
        }
        return (if (neg) "-" else "") + sb + fp
    }
}

/** Free variable names in a formula (not constants, not function names). */
fun Node.freeVars(out: MutableSet<String> = LinkedHashSet(), bound: Set<String> = emptySet()): MutableSet<String> {
    when (this) {
        is Node.Num -> {}
        is Node.Var -> if (name !in Names.CONSTS && name !in bound) out.add(name)
        is Node.Un -> a.freeVars(out, bound)
        is Node.Bin -> { a.freeVars(out, bound); b.freeVars(out, bound) }
        is Node.Call -> {
            if (name in Names.SPECIAL && args.size >= 2) {
                // int(f, x, a, b) binds x; int(f, a, b) binds x; sum binds n
                val v = specialVar(this)
                args[0].freeVars(out, bound + v)
                val rest = if (args.getOrNull(1) is Node.Var && (args[1] as Node.Var).name == v && hasVarArg(this)) args.drop(2) else args.drop(1)
                rest.forEach { it.freeVars(out, bound) }
            } else args.forEach { it.freeVars(out, bound) }
        }
    }
    return out
}

/** Does int/sum/der… name its variable explicitly? */
fun hasVarArg(c: Node.Call): Boolean {
    val n = c.args.size
    val withVar = when (c.name) {
        "int", "sum", "prod" -> n == 4
        "der", "der2", "lim", "solve" -> n == 3
        else -> false
    }
    return withVar && c.args[1] is Node.Var
}

fun specialVar(c: Node.Call): String =
    if (hasVarArg(c)) (c.args[1] as Node.Var).name
    else if (c.name == "sum" || c.name == "prod") "n" else "x"
