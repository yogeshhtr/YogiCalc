package com.yogi.calc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One curve: y = f(x), in a colour. */
class Curve(val text: String, val fn: (Double) -> Double, val color: Int)

/** A point worth marking: a root, a turning point or where two curves meet. */
class Mark(val x: Double, val y: Double, val kind: String, val color: Int)

/** Draws curves with a grid. Drag to move, pinch to zoom, tap to trace. */
@SuppressLint("ViewConstructor")
class GraphView(ctx: Context) : View(ctx) {
    var curves: List<Curve> = emptyList()
    var marks: List<Mark> = emptyList()
    var xMin = -10.0
    var xMax = 10.0
    var yMin = -6.0
    var yMax = 6.0
    var onChange: (() -> Unit)? = null
    var onTrace: ((Double) -> Unit)? = null
    private var traceX: Double? = null

    private val d = resources.displayMetrics.density
    private val grid = Paint().apply { color = 0x22FFFFFF; strokeWidth = d }
    private val axis = Paint().apply { color = 0x88FFFFFF.toInt(); strokeWidth = 1.5f * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; textSize = 10 * d }
    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.TEXT; textSize = 11 * d; typeface = Typeface.DEFAULT_BOLD }
    private val trace = Paint().apply { color = 0x66FFFFFF; strokeWidth = d }

    private fun sx(x: Double) = ((x - xMin) / (xMax - xMin) * width).toFloat()
    private fun sy(y: Double) = ((yMax - y) / (yMax - yMin) * height).toFloat()
    fun wx(px: Float) = xMin + px / width * (xMax - xMin)
    fun wy(py: Float) = yMax - py / height * (yMax - yMin)

    private fun step(span: Double): Double {
        val raw = span / 8
        val p = 10.0.pow(floor(log10(raw)))
        val m = raw / p
        return p * when { m < 1.5 -> 1.0; m < 3.5 -> 2.0; m < 7.5 -> 5.0; else -> 10.0 }
    }

    private fun tick(v: Double, st: Double): String {
        val s = Show.num(Math.round(v / st) * st, 6)
        return if (s == "-0") "0" else s
    }

    override fun onDraw(c: Canvas) {
        if (width == 0) return
        val sxStep = step(xMax - xMin)
        val syStep = step(yMax - yMin)
        var gx = ceil(xMin / sxStep) * sxStep
        while (gx <= xMax) {
            val p = sx(gx)
            c.drawLine(p, 0f, p, height.toFloat(), grid)
            if (abs(gx) > sxStep / 2) c.drawText(tick(gx, sxStep), p + 3 * d, (sy(0.0).coerceIn(12 * d, height - 4 * d)) + 12 * d, text)
            gx += sxStep
        }
        var gy = ceil(yMin / syStep) * syStep
        while (gy <= yMax) {
            val p = sy(gy)
            c.drawLine(0f, p, width.toFloat(), p, grid)
            if (abs(gy) > syStep / 2) c.drawText(tick(gy, syStep), (sx(0.0).coerceIn(2 * d, width - 40 * d)) + 3 * d, p - 3 * d, text)
            gy += syStep
        }
        if (xMin < 0 && xMax > 0) c.drawLine(sx(0.0), 0f, sx(0.0), height.toFloat(), axis)
        if (yMin < 0 && yMax > 0) c.drawLine(0f, sy(0.0), width.toFloat(), sy(0.0), axis)

        val n = max(200, width / 2)
        for (cv in curves) {
            curvePaint.color = cv.color
            val path = Path()
            var pen = false
            var lastY = 0.0
            for (i in 0..n) {
                val x = xMin + (xMax - xMin) * i / n
                val y = try { cv.fn(x) } catch (_: Exception) { Double.NaN }
                if (y.isNaN() || y.isInfinite()) { pen = false; continue }
                val py = sy(y)
                // break the line at jumps like tan(x) asymptotes
                if (pen && abs(y - lastY) > 3 * (yMax - yMin)) pen = false
                val pyc = py.coerceIn(-height * 2f, height * 3f)
                if (!pen) path.moveTo(sx(x), pyc) else path.lineTo(sx(x), pyc)
                pen = true
                lastY = y
            }
            c.drawPath(path, curvePaint)
        }

        for (m in marks) {
            if (m.x < xMin || m.x > xMax || m.y < yMin || m.y > yMax) continue
            dot.color = m.color
            c.drawCircle(sx(m.x), sy(m.y), 5 * d, dot)
            dot.color = C.BG
            c.drawCircle(sx(m.x), sy(m.y), 2.2f * d, dot)
        }

        traceX?.let { tx ->
            if (tx in xMin..xMax) {
                val p = sx(tx)
                c.drawLine(p, 0f, p, height.toFloat(), trace)
                var ty = 14 * d
                for (cv in curves) {
                    val y = try { cv.fn(tx) } catch (_: Exception) { Double.NaN }
                    if (y.isNaN()) continue
                    dot.color = cv.color
                    c.drawCircle(p, sy(y), 6 * d, dot)
                    label.color = cv.color
                    val s = "(${Show.num(tx, 5)}, ${Show.num(y, 5)})"
                    val lx = if (p > width - 150 * d) p - label.measureText(s) - 8 * d else p + 8 * d
                    c.drawText(s, lx, ty + 4 * d, label)
                    ty += 16 * d
                }
            }
        }
    }

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(det: ScaleGestureDetector): Boolean {
            val f = det.scaleFactor.toDouble()
            val cx = wx(det.focusX)
            val cy = wy(det.focusY)
            // pinch sideways zooms x, up-down zooms y, diagonal both
            val fx = if (det.currentSpanX > det.currentSpanY * 0.5f) f else 1.0
            val fy = if (det.currentSpanY > det.currentSpanX * 0.5f) f else 1.0
            xMin = cx - (cx - xMin) / fx; xMax = cx + (xMax - cx) / fx
            yMin = cy - (cy - yMin) / fy; yMax = cy + (yMax - cy) / fy
            moved = true
            invalidate()
            return true
        }
    })

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; downX = e.x; downY = e.y; moved = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> if (!scaler.isInProgress && e.pointerCount == 1) {
                val dx = (e.x - lastX) / width * (xMax - xMin)
                val dy = (e.y - lastY) / height * (yMax - yMin)
                if (abs(e.x - downX) > 8 * d || abs(e.y - downY) > 8 * d) moved = true
                if (moved) {
                    xMin -= dx; xMax -= dx; yMin += dy; yMax += dy
                    invalidate()
                }
                lastX = e.x; lastY = e.y
            }
            MotionEvent.ACTION_POINTER_UP -> { moved = true }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    traceX = wx(e.x)
                    onTrace?.invoke(traceX!!)
                    invalidate()
                } else onChange?.invoke()
            }
        }
        if (e.actionMasked == MotionEvent.ACTION_MOVE && e.pointerCount == 1) lastX = e.x
        return true
    }

    fun zoom(f: Double) {
        val cx = (xMin + xMax) / 2
        val cy = (yMin + yMax) / 2
        xMin = cx - (cx - xMin) * f; xMax = cx + (xMax - cx) * f
        yMin = cy - (cy - yMin) * f; yMax = cy + (yMax - cy) * f
        invalidate()
        onChange?.invoke()
    }

    /** Fits y to the curves over the current x range. */
    fun fitY() {
        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        val ys = ArrayList<Double>()
        for (cv in curves) for (i in 0..400) {
            val y = try { cv.fn(xMin + (xMax - xMin) * i / 400) } catch (_: Exception) { Double.NaN }
            if (!y.isNaN() && !y.isInfinite()) ys.add(y)
        }
        if (ys.isEmpty()) return
        ys.sort()
        // ignore the extreme 2 % so a pole doesn't flatten everything
        lo = min(lo, ys[(ys.size * 0.02).toInt()])
        hi = max(hi, ys[((ys.size - 1) * 0.98).toInt()])
        if (hi - lo < 1e-9) { hi += 1; lo -= 1 }
        val pad = (hi - lo) * 0.12
        yMin = lo - pad
        yMax = hi + pad
        invalidate()
        onChange?.invoke()
    }

    fun clearTrace() {
        traceX = null
        invalidate()
    }
}

/** The Graph tab: up to 3 functions, with roots, turning points and intersections marked. */
class GraphTab(private val a: MainActivity) {
    private val colors = intArrayOf(C.ACCENT, C.ACCENT2, C.PINK)
    private lateinit var graph: GraphView
    private lateinit var info: android.widget.TextView
    private val boxes = ArrayList<LinearLayout>()

    fun build(): View {
        val root = a.vbox()
        root.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(4))
        val top = a.hbox()
        top.addView(a.label("Graph", 22f, C.TEXT, true).lin(0, WRAP, 1f, l = a.dp(6)))
        root.addView(top)
        val defaults = listOf("sin(x)", "x^2/10 - 2", "")
        for (i in 0 until 3) {
            val row = a.hbox()
            row.addView(a.label("y${Show.sub((i + 1).toString())} =", 15f, colors[i], true).lin(WRAP, WRAP, r = a.dp(6)))
            val box = a.mathInput("f(x)", Store.str("g_f$i", defaults[i]), preview = false)
            row.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
            root.addView(row)
            boxes.add(box)
            box.edit.setOnEditorActionListener { _, _, _ -> redraw(); false }
        }
        val acts = a.hbox()
        acts.addView(a.pill("Plot", C.ACCENT) { redraw() }.lin(0, WRAP, 1f, r = a.dp(4)))
        acts.addView(a.pill("Fit", C.KEY_OP) { graph.fitY(); }.lin(0, WRAP, 1f, r = a.dp(4)))
        acts.addView(a.pill("＋", C.KEY_OP) { graph.zoom(0.5) }.lin(0, WRAP, 0.7f, r = a.dp(4)))
        acts.addView(a.pill("−", C.KEY_OP) { graph.zoom(2.0) }.lin(0, WRAP, 0.7f, r = a.dp(4)))
        acts.addView(a.pill("Reset", C.KEY_OP) { reset() }.lin(0, WRAP, 1f))
        root.addView(acts.lin(t = a.dp(4), b = a.dp(4)))

        graph = GraphView(a)
        graph.background = rounded(0x33000000, a.dpf(16f), a.dp(1), C.LINE)
        graph.xMin = Store.str("g_x0", "-10").toDoubleOrNull() ?: -10.0
        graph.xMax = Store.str("g_x1", "10").toDoubleOrNull() ?: 10.0
        graph.yMin = Store.str("g_y0", "-6").toDoubleOrNull() ?: -6.0
        graph.yMax = Store.str("g_y1", "6").toDoubleOrNull() ?: 6.0
        graph.onChange = { saveView(); findMarks() }
        graph.onTrace = { x -> traceInfo(x) }
        root.addView(graph, LinearLayout.LayoutParams(MATCH, 0, 1f))
        info = a.label("Drag to move · pinch to zoom · tap to read values", 13f, C.SUB)
        info.setPadding(a.dp(6), a.dp(6), a.dp(6), a.dp(2))
        info.maxLines = 5
        root.addView(info)
        redraw()
        return root
    }

    private fun saveView() {
        Store.setStr("g_x0", graph.xMin.toString()); Store.setStr("g_x1", graph.xMax.toString())
        Store.setStr("g_y0", graph.yMin.toString()); Store.setStr("g_y1", graph.yMax.toString())
    }

    private fun reset() {
        graph.xMin = -10.0; graph.xMax = 10.0; graph.yMin = -6.0; graph.yMax = 6.0
        graph.clearTrace()
        saveView()
        findMarks()
        graph.invalidate()
    }

    private fun redraw() {
        val list = ArrayList<Curve>()
        val errors = ArrayList<String>()
        val ev = Engine.ev
        boxes.forEachIndexed { i, b ->
            val t = b.value
            Store.setStr("g_f$i", t)
            if (t.isEmpty()) return@forEachIndexed
            try {
                val body = if (t.startsWith("y=") || t.startsWith("y =")) t.substringAfter('=') else t
                val node = ev.parse(body)
                val wasDeg = ev.deg
                val fn: (Double) -> Double = { x ->
                    // graphs always use radians
                    ev.deg = false
                    val old = ev.vars["x"]
                    ev.vars["x"] = x
                    try { ev.eval(node) } catch (_: Exception) { Double.NaN } finally {
                        if (old == null) ev.vars.remove("x") else ev.vars["x"] = old
                        ev.deg = wasDeg
                    }
                }
                list.add(Curve(t, fn, colors[i]))
            } catch (e: CalcError) {
                errors.add("y${i + 1}: ${e.message}")
            }
        }
        graph.curves = list
        graph.clearTrace()
        findMarks()
        if (errors.isNotEmpty()) info.text = "⚠ " + errors.joinToString("\n")
    }

    /** Roots, turning points and intersections in view. */
    private fun findMarks() {
        val marks = ArrayList<Mark>()
        val x0 = graph.xMin
        val x1 = graph.xMax
        for (cv in graph.curves) {
            try {
                for (r in Calculus.allRoots(cv.fn, x0, x1, 1500).take(30)) marks.add(Mark(r, 0.0, "root", cv.color))
                val turning = Calculus.allRoots({ x -> Calculus.derivative(cv.fn, x) }, x0, x1, 600).take(20)
                for (t in turning) {
                    val y = cv.fn(t)
                    if (!y.isNaN()) marks.add(Mark(t, y, "turn", cv.color))
                }
            } catch (_: Exception) {}
        }
        val cs = graph.curves
        for (i in cs.indices) for (j in i + 1 until cs.size) {
            try {
                for (r in Calculus.allRoots({ x -> cs[i].fn(x) - cs[j].fn(x) }, x0, x1, 1500).take(20)) {
                    marks.add(Mark(r, cs[i].fn(r), "meet", C.TEXT))
                }
            } catch (_: Exception) {}
        }
        graph.marks = marks
        graph.invalidate()
        val roots = marks.filter { it.kind == "root" }.take(6).joinToString(", ") { Show.num(it.x, 5) }
        val meet = marks.filter { it.kind == "meet" }.take(4).joinToString(", ") { "(${Show.num(it.x, 4)}, ${Show.num(it.y, 4)})" }
        val sb = StringBuilder()
        if (roots.isNotEmpty()) sb.append("● Roots: $roots")
        if (meet.isNotEmpty()) sb.append(if (sb.isEmpty()) "" else "\n").append("● Curves meet at: $meet")
        if (sb.isEmpty()) sb.append("Drag to move · pinch to zoom · tap to read values")
        info.text = sb.toString()
    }

    private fun traceInfo(x: Double) {
        val sb = StringBuilder("x = ${Show.num(x, 6)}")
        for (cv in graph.curves) {
            val y = cv.fn(x)
            val slope = Calculus.derivative(cv.fn, x)
            sb.append("\n").append("${cv.text}:  y = ${Show.num(y, 6)},  slope = ${Show.num(slope, 5)}")
        }
        info.text = sb.toString()
    }
}
