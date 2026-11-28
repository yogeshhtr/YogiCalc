package com.yogi.calc

/**
 * The calculator's memory: angle mode, Ans, your variables (a = 5) and functions (f(x) = x² + 1),
 * plus the history. One shared [Eval] so a function you define can be used in every tab.
 */
object Engine {
    val ev = Eval()

    class Out(val text: String, val value: Double?, val note: String = "", val isError: Boolean = false)

    private val FN_DEF = Regex("^\\s*([A-Za-z][A-Za-z0-9_]*)\\s*\\(\\s*([A-Za-z][A-Za-z0-9_]*(?:\\s*,\\s*[A-Za-z][A-Za-z0-9_]*)*)\\s*\\)\\s*=(.+)$")
    private val ASSIGN = Regex("^\\s*([A-Za-z][A-Za-z0-9_]*)\\s*=(.+)$")

    fun load() {
        ev.deg = Store.bool("deg", true)
        ev.vars.clear()
        for (s in Store.list("vars")) {
            val i = s.indexOf('=')
            if (i > 0) s.substring(i + 1).toDoubleOrNull()?.let { ev.vars[s.substring(0, i)] = it }
        }
        for (s in Store.list("fns")) try { define(s, save = false) } catch (_: Exception) {}
    }

    fun save() {
        Store.setList("vars", ev.vars.map { "${it.key}=${it.value}" })
        Store.setList("fns", ev.fns.values.map { it.text })
    }

    fun setDeg(d: Boolean) {
        ev.deg = d
        Store.setBool("deg", d)
    }

    val history: MutableList<String> by lazy { Store.list("history") }

    fun addHistory(expr: String, result: String) {
        history.add(0, "$expr\u0001$result")
        while (history.size > 80) history.removeAt(history.size - 1)
        Store.setList("history", history)
    }

    fun clearHistory() {
        history.clear()
        Store.setList("history", history)
    }

    /** "f(x, y) = x² + y" → saves the function. Returns its name. */
    private fun define(line: String, save: Boolean = true): String {
        val m = FN_DEF.find(line) ?: throw CalcError("Write a function like  f(x) = x^2 + 1")
        val name = m.groupValues[1]
        if (name in Names.FUNCS || name in Names.CONSTS) throw CalcError("'$name' is already a built-in name")
        val params = m.groupValues[2].split(",").map { it.trim() }
        val body = Parser.parse(m.groupValues[3], ev.vars.keys + params + "Ans", ev.fns.keys + name)
        ev.fns[name] = UserFn(params, body, "$name(${params.joinToString(", ")}) = ${m.groupValues[3].trim()}")
        if (save) save()
        return name
    }

    /** Works out one line of the calculator: a sum, an assignment, a function definition, or an equation. */
    fun run(line0: String): Out {
        val line = line0.trim()
        if (line.isEmpty()) throw CalcError("Type something first")

        FN_DEF.find(line)?.let { m ->
            if (m.groupValues[1] !in Names.FUNCS) {
                val name = define(line)
                val f = ev.fns[name]!!
                return Out("✔ ${Show.pretty(Node.Call(name, f.params.map { Node.Var(it) }))} = ${Show.pretty(f.body)}", null,
                    "Saved. Use it anywhere, e.g. $name(2)")
            }
        }

        val eqCount = line.count { it == '=' }
        if (eqCount > 1) throw CalcError("Use only one =")

        ASSIGN.find(line)?.let { m ->
            val name = m.groupValues[1]
            if (name !in Names.FUNCS && name !in Names.CONSTS) {
                val rhs = try { ev.parse(m.groupValues[2]) } catch (_: CalcError) { null }
                if (rhs != null) {
                    val missing = rhs.freeVars().filter { it !in ev.vars }
                    if (missing.isEmpty()) {
                        val v = ev.eval(rhs)
                        if (v.isNaN()) throw CalcError("Math error")
                        ev.vars[name] = v
                        ev.vars["Ans"] = v
                        save()
                        return Out("$name = ${Show.grouped(v)}", v, "Saved as '$name'")
                    }
                }
            }
        }

        if (eqCount == 1) return solveEquation(line)

        val node = ev.parse(line)
        val v = ev.eval(node)
        if (v.isNaN()) throw CalcError("Math error (no real answer)")
        ev.vars["Ans"] = v
        return Out(Show.grouped(v), v)
    }

    private fun solveEquation(line: String): Out {
        val (l, r) = line.split("=")
        val h = Node.Bin('-', ev.parse(l), ev.parse(r))
        val free = h.freeVars()
        var unknowns = free.filter { it !in ev.vars }
        // x was given a value earlier, but an equation in x means "solve for x"
        if (unknowns.isEmpty() && "x" in free) unknowns = listOf("x")
        if (unknowns.isEmpty()) {
            val d = ev.eval(h)
            return Out(if (kotlin.math.abs(d) < 1e-9) "True ✓" else "False ✗", null,
                "left − right = ${Show.num(d)}")
        }
        if (unknowns.size > 1) throw CalcError("More than one unknown (${unknowns.joinToString(", ")}). Use Solve → Equation system.")
        val v = unknowns[0]
        val roots = ev.withVar(v, h) { f ->
            val near = Calculus.allRoots(f, -100.0, 100.0, 8000)
            val far = Calculus.allRoots(f, -1e5, 1e5, 20000).filter { kotlin.math.abs(it) > 100 }
            val all = (near + far).toMutableList()
            if (all.isEmpty()) all.add(Calculus.solveNear(f, 1.0))
            all.distinctBy { Show.num(it, 9) }
        }
        if (roots.isEmpty()) throw CalcError("No real solution found")
        ev.vars["Ans"] = roots[0]
        val txt = roots.take(12).joinToString("   or   ") { "$v = ${Show.num(it)}" }
        val extra = if (roots.size > 12) "… and ${roots.size - 12} more" else
            if (roots.size == 1) "Ans = this value" else "${roots.size} real solutions · Ans = the first"
        return Out(txt, roots[0], extra)
    }
}
