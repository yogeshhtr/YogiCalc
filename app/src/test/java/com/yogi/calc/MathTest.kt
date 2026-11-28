package com.yogi.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

class MathTest {
    private fun ev(s: String, deg: Boolean = false, vars: Map<String, Double> = emptyMap()): Double {
        val e = Eval(deg)
        e.vars.putAll(vars)
        return e.evalText(s)
    }

    private fun near(expect: Double, got: Double, tol: Double = 1e-9) {
        assertTrue("expected $expect but got $got", abs(expect - got) <= tol * maxOf(1.0, abs(expect)))
    }

    @Test fun basics() {
        near(14.0, ev("2+3*4"))
        near(-4.0, ev("-2^2"))
        near(0.5, ev("2^-1"))
        near(14.0, ev("2(3+4)"))
        near(2 * PI, ev("2π"))
        near(2 * PI, ev("2pi"))
        near(120.0, ev("5!"))
        near(0.2, ev("20%"))
        near(4.0, ev("√16"))
        near(-2.0, ev("(-8)^(1/3)"))
        near(300.0, ev("3E2"))
        near(0.0015, ev("1.5E-3"))
        near(E, ev("e"))
        near(6.0, ev("2x", vars = mapOf("x" to 3.0)))
        near(9.0, ev("x²", vars = mapOf("x" to 3.0)))
        near(256.0, ev("2^2^3"))
        near(7.0, ev("|3 - 10|"))
        near(10.0, ev("nCr(5, 2)"))
        near(1.0, ev("mod(7, 3)"))
        near(4.0, ev("log(16, 2)"))
        near(3.0, ev("(1+2"))   // forgiving missing bracket
    }

    @Test fun degreesAndRadians() {
        near(0.5, ev("sin(30)", deg = true))
        near(0.0, ev("sin(180)", deg = true))
        near(0.0, ev("cos(90)", deg = true))
        near(30.0, ev("asin(0.5)", deg = true))
        near(0.5, ev("sin(30°)"))
        near(0.0, ev("sin(pi)"))
        near(0.5, ev("sin 30", deg = true))
        assertTrue(ev("tan(90)", deg = true).isNaN())
    }

    @Test fun specialFunctions() {
        near(sqrt(PI), ev("gamma(0.5)"), 1e-12)
        near(24.0, ev("gamma(5)"))
        near(0.8427007929497149, ev("erf(1)"), 1e-12)
        near(0.9772498680518208, ev("ncdf(2)"), 1e-10)
        near(12.0, ev("lcm(4, 6)"))
        near(2.0, ev("gcd(4, 6)"))
    }

    @Test fun integrals() {
        near(1.0 / 3, ev("int(x^2, 0, 1)"), 1e-12)
        near(sqrt(PI), ev("int(exp(-x^2), -inf, inf)"), 1e-9)
        near(1.8519370519824663, ev("int(sin(x)/x, 0, pi)"), 1e-10)
        near(2.0, ev("int(1/sqrt(x), 0, 1)"), 1e-6)
        near(1.0, ev("int(exp(-t), t, 0, inf)"), 1e-10)
        near(-0.5, ev("int(x, 1, 0)"), 1e-12)
    }

    @Test fun derivativesLimitsSeries() {
        near(12.0, ev("der(x^3, 2)"), 1e-8)
        near(12.0, ev("der2(x^3, 2)"), 1e-5)
        near(cos(1.0), ev("der(sin(x), 1)"), 1e-9)
        near(1.0, ev("lim(sin(x)/x, 0)"), 1e-8)
        near(E, ev("lim((1+1/x)^x, inf)"), 1e-5)
        near(0.5, ev("lim((1-cos(x))/x^2, 0)"), 1e-6)
        try { ev("lim(1/x, 0)"); fail("1/x at 0 has no two-sided limit") } catch (_: CalcError) {}
        assertEquals(Double.POSITIVE_INFINITY, ev("lim(1/x^2, 0)"), 0.0)
        near(5050.0, ev("sum(n, 1, 100)"))
        near(PI * PI / 6, ev("sum(1/n^2, 1, inf)"), 1e-9)
        near(ln(2.0), ev("sum((-1)^(n+1)/n, 1, inf)"), 1e-7)
        near(E, ev("sum(1/n!, 0, inf)"), 1e-12)
        near(120.0, ev("prod(n, 1, 5)"))
        near(sqrt(2.0), ev("solve(x^2 - 2, 1)"), 1e-12)
    }

    @Test fun symbolic() {
        val e = Eval()
        assertEquals("2*x", Show.text(Sym.diff(e.parse("x^2"), "x")))
        assertEquals("cos(x)", Show.text(Sym.diff(e.parse("sin(x)"), "x")))
        val d = Sym.diff(e.parse("sin(x^2)"), "x")
        near(2 * cos(1.0), e.withVar("x", d) { it(1.0) })
        val d2 = Sym.diff(e.parse("x^x"), "x")
        near(4 * (ln(2.0) + 1), e.withVar("x", d2) { it(2.0) })
        val (c, _) = Sym.taylor(e, e.parse("exp(x)"), "x", 0.0, 3)
        near(1.0 / 6, c[3], 1e-12)
    }

    @Test fun roots() {
        val r = Calculus.allRoots({ x -> x * x - 4 }, -10.0, 10.0)
        assertEquals(2, r.size)
        near(-2.0, r[0]); near(2.0, r[1])
        val t = Calculus.allRoots({ x -> x * x }, -3.0, 3.0)
        assertEquals(1, t.size)
        near(0.0, t[0] + 1.0 - 1.0, 1e-6)
        // tan has poles, not roots, at ±π/2
        val tr = Calculus.allRoots({ x -> Math.tan(x) }, -2.0, 2.0)
        assertEquals(1, tr.size)
    }

    @Test fun polynomials() {
        val r = Algebra.polyRoots(listOf(1.0, -6.0, 11.0, -6.0))
        near(1.0, r[0].re, 1e-10); near(2.0, r[1].re, 1e-10); near(3.0, r[2].re, 1e-10)
        val c = Algebra.polyRoots(listOf(1.0, 0.0, 1.0))
        near(0.0, c[0].re); near(1.0, abs(c[0].im))
        val q = Algebra.polyRoots(listOf(1.0, 0.0, 0.0, 0.0, 0.0, -1.0))   // 5th roots of unity
        assertEquals(5, q.size)
        q.forEach { near(1.0, it.abs(), 1e-10) }
    }

    @Test fun matricesAndSystems() {
        val e = Eval()
        val a = Algebra.parseMatrix("1 2\n3 4", e)
        near(-2.0, Algebra.det(a))
        val inv = Algebra.inverse(a)
        near(-2.0, inv[0][0]); near(1.0, inv[0][1]); near(1.5, inv[1][0]); near(-0.5, inv[1][1])
        val (_, eig) = Algebra.eigen(Algebra.parseMatrix("2 0 0\n0 3 4\n0 4 9", e))
        val vals = eig.map { it.re }.sorted()
        near(1.0, vals[0], 1e-9); near(2.0, vals[1], 1e-9); near(11.0, vals[2], 1e-9)
        val s = Algebra.solveSystem(listOf("2x + y - z = 8", "-3x - y + 2z = -11", "-2x + y + 2z = -3"), e)
        assertTrue(s.linear)
        near(2.0, s.values[s.names.indexOf("x")]); near(3.0, s.values[s.names.indexOf("y")]); near(-1.0, s.values[s.names.indexOf("z")])
        val n = Algebra.solveSystem(listOf("x^2 + y^2 = 25", "x - y = 1"), e)
        assertTrue(!n.linear)
        val x = n.values[n.names.indexOf("x")]
        val y = n.values[n.names.indexOf("y")]
        near(25.0, x * x + y * y, 1e-8); near(1.0, x - y, 1e-8)
    }

    @Test fun statistics() {
        val d = Algebra.describe(doubleArrayOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0)).toMap()
        assertEquals("5", d["Mean x̄"])
        assertEquals("2", d["Std dev σ (population)"])
        assertEquals("4", d["Mode"])
        val fits = Algebra.fits(doubleArrayOf(1.0, 2.0, 3.0, 4.0), doubleArrayOf(3.0, 5.0, 7.0, 9.0))
        near(1.0, fits[0].r2, 1e-12)
    }

    @Test fun pso() {
        val rastrigin = { x: DoubleArray -> 20 + x.sumOf { it * it - 10 * cos(2 * PI * it) } }
        val r = Pso.minimize(doubleArrayOf(-5.12, -5.12), doubleArrayOf(5.12, 5.12), rastrigin, Pso.Settings(40, 400, 0.1, 42))
        assertTrue("Rastrigin min ${r.value}", r.value < 1e-6)
        val rosen = { x: DoubleArray -> (1 - x[0]) * (1 - x[0]) + 100 * (x[1] - x[0] * x[0]) * (x[1] - x[0] * x[0]) }
        val b = Pso.minimize(doubleArrayOf(-2.0, -1.0), doubleArrayOf(2.0, 3.0), rosen, Pso.Settings(40, 400, 0.1, 7))
        near(1.0, b.best[0], 1e-4); near(1.0, b.best[1], 1e-4)
        // box problem: max (30-2c)(20-2c)c  →  c ≈ 3.9237
        val box = Pso.minimize(doubleArrayOf(0.0), doubleArrayOf(10.0), { x -> -(30 - 2 * x[0]) * (20 - 2 * x[0]) * x[0] }, Pso.Settings(30, 200, 0.1, 3))
        near((50 - sqrt(700.0)) / 6, box.best[0], 1e-6)
    }

    @Test fun formsAndUnits() {
        assertEquals("0.3", Show.num(0.1 + 0.2))
        assertEquals("3/4", Units.exactForm(0.75))
        assertEquals("π/2", Units.exactForm(PI / 2))
        assertEquals("√2", Units.exactForm(sqrt(2.0)))
        assertEquals("√3/2", Units.exactForm(sqrt(3.0) / 2))
        val area = Units.ALL.first { it.name == "Area" }
        val ropani = area.units.first { it.sym == "ropani" }
        val aana = area.units.first { it.sym == "aana" }
        near(16.0, Units.convert(1.0, ropani, aana), 1e-12)
        near(508.737047, ropani.toBase(1.0), 1e-8)
        val temp = Units.ALL.first { it.name == "Temperature" }
        near(212.0, Units.convert(100.0, temp.units[0], temp.units[1]))
        val ad = Bs.toAd(BsDate(2081, 1, 1))
        assertEquals(AdDate(2024, 4, 13), ad)
        assertEquals(BsDate(2000, 1, 1), Bs.toBs(AdDate(1943, 4, 14)))
        assertEquals("1111 1111", Units.showBase(Units.parseBase("255", 10), 2))
    }

    @Test fun parserErrors() {
        for (bad in listOf("", "2+", "sin", "(*)", "3 # 4")) {
            try { ev(bad); fail("'$bad' should fail") } catch (_: CalcError) {}
        }
    }
}
