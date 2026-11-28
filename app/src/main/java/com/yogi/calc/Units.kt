package com.yogi.calc

import java.math.BigInteger

/** One unit: how to go to and from the category's base unit. */
class UnitDef(val name: String, val sym: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double) {
    constructor(name: String, sym: String, factor: Double) : this(name, sym, { it * factor }, { it / factor })
}

class Category(val icon: String, val name: String, val units: List<UnitDef>, val note: String = "")

object Units {
    private fun u(name: String, sym: String, f: Double) = UnitDef(name, sym, f)

    private const val SQFT = 0.09290304

    val ALL: List<Category> = listOf(
        Category("📏", "Length", listOf(
            u("Millimetre", "mm", 1e-3), u("Centimetre", "cm", 1e-2), u("Metre", "m", 1.0), u("Kilometre", "km", 1e3),
            u("Inch", "in", 0.0254), u("Foot", "ft", 0.3048), u("Yard", "yd", 0.9144), u("Mile", "mi", 1609.344),
            u("Nautical mile", "nmi", 1852.0), u("Micrometre", "µm", 1e-6), u("Nanometre", "nm", 1e-9),
            u("Haat (हात)", "haat", 0.4572), u("Kos (कोस, approx.)", "kos", 3218.688),
            u("Astronomical unit", "AU", 1.495978707e11), u("Light-year", "ly", 9.4607304725808e15)
        )),
        Category("🗺️", "Area", listOf(
            u("Square metre", "m²", 1.0), u("Square foot", "ft²", SQFT), u("Ropani (रोपनी)", "ropani", 5476 * SQFT),
            u("Aana (आना)", "aana", 342.25 * SQFT), u("Paisa (पैसा)", "paisa", 85.5625 * SQFT), u("Daam (दाम)", "daam", 21.390625 * SQFT),
            u("Bigha (बिघा)", "bigha", 72900 * SQFT), u("Kattha (कट्ठा)", "kattha", 3645 * SQFT), u("Dhur (धुर)", "dhur", 182.25 * SQFT),
            u("Square centimetre", "cm²", 1e-4), u("Square kilometre", "km²", 1e6), u("Hectare", "ha", 1e4),
            u("Acre", "ac", 4046.8564224), u("Square yard", "yd²", 0.83612736), u("Square inch", "in²", 6.4516e-4),
            u("Square mile", "mi²", 2589988.110336)
        ), "Hill system: 1 ropani = 16 aana = 64 paisa = 256 daam. Terai: 1 bigha = 20 kattha = 400 dhur."),
        Category("⚖️", "Weight", listOf(
            u("Kilogram", "kg", 1.0), u("Gram", "g", 1e-3), u("Milligram", "mg", 1e-6), u("Tonne", "t", 1000.0),
            u("Quintal", "q", 100.0), u("Tola (तोला)", "tola", 0.01166375), u("Lal (लाल)", "lal", 0.0001166375),
            u("Dharni (धार्नी)", "dharni", 2.3943), u("Ser (सेर)", "ser", 0.7981), u("Pau (पाउ)", "pau", 0.199525),
            u("Pound", "lb", 0.45359237), u("Ounce", "oz", 0.028349523125), u("Stone", "st", 6.35029318), u("Carat", "ct", 2e-4)
        ), "1 tola = 100 lal = 11.664 g · 1 dharni = 3 ser = 12 pau"),
        Category("🧪", "Volume", listOf(
            u("Litre", "L", 1e-3), u("Millilitre", "mL", 1e-6), u("Cubic metre", "m³", 1.0), u("Cubic centimetre", "cm³", 1e-6),
            u("Mana (माना, approx.)", "mana", 0.568261e-3), u("Pathi (पाथी, approx.)", "pathi", 4.54609e-3), u("Muri (मुरी, approx.)", "muri", 90.9218e-3),
            u("US gallon", "gal", 3.785411784e-3), u("UK gallon", "UK gal", 4.54609e-3), u("Cubic foot", "ft³", 0.028316846592),
            u("Cubic inch", "in³", 1.6387064e-5), u("US cup", "cup", 2.365882365e-4), u("Tablespoon", "tbsp", 1.478676478125e-5),
            u("Teaspoon", "tsp", 4.92892159375e-6), u("US fluid ounce", "fl oz", 2.95735295625e-5)
        ), "1 muri = 20 pathi = 160 mana"),
        Category("🌡️", "Temperature", listOf(
            UnitDef("Celsius", "°C", { it }, { it }),
            UnitDef("Fahrenheit", "°F", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }),
            UnitDef("Kelvin", "K", { it - 273.15 }, { it + 273.15 }),
            UnitDef("Rankine", "°R", { (it - 491.67) * 5 / 9 }, { (it + 273.15) * 9 / 5 })
        )),
        Category("🚀", "Speed", listOf(
            u("Kilometre/hour", "km/h", 1 / 3.6), u("Metre/second", "m/s", 1.0), u("Mile/hour", "mph", 0.44704),
            u("Knot", "kn", 1852.0 / 3600), u("Foot/second", "ft/s", 0.3048), u("Mach (sea level)", "Ma", 340.29),
            u("Speed of light", "c", 299792458.0)
        )),
        Category("⏱️", "Time", listOf(
            u("Second", "s", 1.0), u("Millisecond", "ms", 1e-3), u("Microsecond", "µs", 1e-6), u("Nanosecond", "ns", 1e-9),
            u("Minute", "min", 60.0), u("Hour", "h", 3600.0), u("Day", "d", 86400.0), u("Week", "wk", 604800.0),
            u("Month (average)", "mo", 2629800.0), u("Year (365.25 d)", "yr", 31557600.0), u("Decade", "dec", 315576000.0)
        )),
        Category("💧", "Flow", listOf(
            u("Cubic metre/second", "m³/s", 1.0), u("Litre/second", "L/s", 1e-3), u("Litre/minute", "L/min", 1e-3 / 60),
            u("Cubic metre/hour", "m³/h", 1.0 / 3600), u("Cusec (ft³/s)", "cfs", 0.028316846592),
            u("Million litres/day", "MLD", 1000.0 / 86400), u("US gallon/minute", "gpm", 6.30901964e-5),
            u("UK gallon/minute", "UK gpm", 7.57681667e-5)
        )),
        Category("🎈", "Pressure", listOf(
            u("Pascal", "Pa", 1.0), u("Kilopascal", "kPa", 1e3), u("Megapascal", "MPa", 1e6), u("Bar", "bar", 1e5),
            u("Atmosphere", "atm", 101325.0), u("PSI", "psi", 6894.757293168), u("mm of mercury", "mmHg", 133.322387415),
            u("Metre of water", "mH₂O", 9806.65), u("Inch of mercury", "inHg", 3386.389), u("kgf/cm²", "kgf/cm²", 98066.5)
        )),
        Category("⚡", "Energy", listOf(
            u("Joule", "J", 1.0), u("Kilojoule", "kJ", 1e3), u("Megajoule", "MJ", 1e6), u("Calorie", "cal", 4.184),
            u("Kilocalorie", "kcal", 4184.0), u("Watt-hour", "Wh", 3600.0), u("Kilowatt-hour (unit)", "kWh", 3.6e6),
            u("Megawatt-hour", "MWh", 3.6e9), u("BTU", "BTU", 1055.05585262), u("Electron-volt", "eV", 1.602176634e-19),
            u("Foot-pound", "ft·lbf", 1.3558179483), u("Tonne of TNT", "tTNT", 4.184e9)
        )),
        Category("🔌", "Power", listOf(
            u("Watt", "W", 1.0), u("Kilowatt", "kW", 1e3), u("Megawatt", "MW", 1e6), u("Gigawatt", "GW", 1e9),
            u("Horsepower", "hp", 745.69987158), u("Metric horsepower", "PS", 735.49875), u("BTU/hour", "BTU/h", 0.29307107),
            u("Kilocalorie/hour", "kcal/h", 1.163), u("Ton of refrigeration", "TR", 3516.8528)
        )),
        Category("🏋️", "Force", listOf(
            u("Newton", "N", 1.0), u("Kilonewton", "kN", 1e3), u("Kilogram-force", "kgf", 9.80665),
            u("Tonne-force", "tf", 9806.65), u("Pound-force", "lbf", 4.4482216152605), u("Dyne", "dyn", 1e-5)
        )),
        Category("🧱", "Density", listOf(
            u("kg/m³", "kg/m³", 1.0), u("g/cm³", "g/cm³", 1000.0), u("g/L", "g/L", 1.0), u("lb/ft³", "lb/ft³", 16.01846337),
            u("lb/US gal", "lb/gal", 119.826427)
        )),
        Category("💾", "Data", listOf(
            u("Bit", "b", 0.125), u("Byte", "B", 1.0), u("Kilobyte", "KB", 1e3), u("Megabyte", "MB", 1e6),
            u("Gigabyte", "GB", 1e9), u("Terabyte", "TB", 1e12), u("Kibibyte", "KiB", 1024.0), u("Mebibyte", "MiB", 1048576.0),
            u("Gibibyte", "GiB", 1073741824.0), u("Tebibyte", "TiB", 1099511627776.0), u("Megabit", "Mb", 1.25e5)
        )),
        Category("📐", "Angle", listOf(
            u("Degree", "°", Math.PI / 180), u("Radian", "rad", 1.0), u("Gradian", "gon", Math.PI / 200),
            u("Arc minute", "′", Math.PI / 10800), u("Arc second", "″", Math.PI / 648000), u("Revolution", "rev", 2 * Math.PI)
        )),
        Category("〰️", "Frequency", listOf(
            u("Hertz", "Hz", 1.0), u("Kilohertz", "kHz", 1e3), u("Megahertz", "MHz", 1e6), u("Gigahertz", "GHz", 1e9),
            u("Revolutions/minute", "rpm", 1.0 / 60), u("Radians/second", "rad/s", 1 / (2 * Math.PI))
        )),
        Category("⛽", "Fuel use", listOf(
            UnitDef("Kilometre/litre", "km/L", { it }, { it }),
            UnitDef("Litre/100 km", "L/100km", { if (it == 0.0) Double.POSITIVE_INFINITY else 100 / it }, { if (it == 0.0) Double.POSITIVE_INFINITY else 100 / it }),
            UnitDef("Miles/US gallon", "mpg", { it * 0.425143707 }, { it / 0.425143707 }),
            UnitDef("Miles/UK gallon", "mpg UK", { it * 0.354006189 }, { it / 0.354006189 })
        ))
    )

    fun convert(v: Double, from: UnitDef, to: UnitDef): Double = to.fromBase(from.toBase(v))

    // ------------------------------------------------------------ number bases

    /** Reads a whole number written in [base] (2–36). Allows a leading minus. */
    fun parseBase(s: String, base: Int): BigInteger {
        val t = s.trim().replace(" ", "").replace("_", "")
        if (t.isEmpty()) throw CalcError("Type a number")
        return try { BigInteger(t, base) } catch (_: NumberFormatException) { throw CalcError("'$t' isn't a base-$base number") }
    }

    fun showBase(n: BigInteger, base: Int): String {
        val s = n.toString(base).uppercase()
        // group digits for reading: binary in 4s, others in 3s or 4s
        val group = when (base) { 2, 16 -> 4; 10, 8 -> 3; else -> 0 }
        if (group == 0) return s
        val neg = s.startsWith("-")
        val body = if (neg) s.substring(1) else s
        val sb = StringBuilder()
        for (i in body.indices) {
            if (i > 0 && (body.length - i) % group == 0) sb.append(if (base == 10) ',' else ' ')
            sb.append(body[i])
        }
        return (if (neg) "-" else "") + sb
    }

    /** "1/3" → "0.333…", or a fraction for a decimal: 0.75 → 3/4. Continued fractions. */
    fun toFraction(v: Double, maxDen: Long = 1_000_000): Pair<Long, Long>? {
        if (v.isNaN() || v.isInfinite() || Math.abs(v) > 1e12) return null
        val neg = v < 0
        var x = Math.abs(v)
        var h0 = 0L
        var h1 = 1L
        var k0 = 1L
        var k1 = 0L
        val target = Math.abs(v)
        for (step in 0 until 40) {
            val a = Math.floor(x).toLong()
            val h2 = a * h1 + h0
            val k2 = a * k1 + k0
            if (k2 > maxDen) break
            h0 = h1; h1 = h2; k0 = k1; k1 = k2
            if (Math.abs(h1.toDouble() / k1 - target) <= 1e-12 * Math.max(1.0, target)) return (if (neg) -h1 else h1) to k1
            val frac = x - a
            if (frac < 1e-15) break
            x = 1 / frac
        }
        return null
    }

    /** A short exact form, if the number looks like one: 3/4, 2π/3, √2, √3/2 … */
    fun exactForm(v: Double): String? {
        if (v.isNaN() || v.isInfinite() || v == 0.0 || v == Math.rint(v)) return null
        toFraction(v, 10000)?.let { (p, q) -> if (q > 1) return "$p/$q" }
        // multiple of π
        toFraction(v / Math.PI, 1000)?.let { (p, q) ->
            val pp = when (p) { 1L -> ""; -1L -> "-"; else -> p.toString() }
            return if (q == 1L) "${pp}π" else "${pp}π/$q"
        }
        // square roots: v = (p/q)·√k
        val sq = v * v
        toFraction(sq, 10000)?.let { (p, q) ->
            val sign = if (v < 0) "-" else ""
            if (q == 1L) return "$sign√$p"
            // √(p/q) = √(p·q)/q, then pull square factors out: √12/4 → √3/2
            var inner = p * q
            var outside = 1L
            var f = 2L
            while (f * f <= inner) {
                while (inner % (f * f) == 0L) { inner /= f * f; outside *= f }
                f++
            }
            val g = gcd(outside, q)
            val top = outside / g
            val den = q / g
            val head = (if (top == 1L) "" else top.toString()) + "√$inner"
            return if (den == 1L) "$sign$head" else "$sign$head/$den"
        }
        return null
    }

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) Math.abs(a) else gcd(b, a % b)
}
