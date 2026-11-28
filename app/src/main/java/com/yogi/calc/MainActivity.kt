package com.yogi.calc

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/** Five tabs: Calc, Solve, Graph, Convert, PSO. */
class MainActivity : AppCompatActivity() {
    val handler = Handler(Looper.getMainLooper())

    private lateinit var content: FrameLayout
    private val nav = mutableListOf<Pair<TextView, TextView>>()
    var current = -1
        private set
    private val tabs = listOf("🧮" to "Calc", "∫" to "Solve", "📈" to "Graph", "🔁" to "Convert", "🐝" to "PSO")

    /** A page opened inside a tab (a Solve tool, say): back closes it. */
    private var subBack: (() -> Unit)? = null

    /** Runs when the tab is left (stops a running PSO, for example). */
    var onLeave: (() -> Unit)? = null

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val sb = subBack
            when {
                sb != null -> { subBack = null; sb() }
                current != 0 -> show(0)
                else -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        Engine.load()
        window.statusBarColor = C.BG
        window.navigationBarColor = C.NAV

        val root = vbox()
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(C.BG, C.BG2, C.NAV))
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val bar = hbox()
        bar.setBackgroundColor(C.NAV)
        bar.setPadding(0, dp(5), 0, dp(5))
        tabs.forEachIndexed { i, (icon, name) ->
            val item = vbox()
            item.gravity = Gravity.CENTER
            item.background = ripple(0x00000000, 14f)
            item.setPadding(0, dp(3), 0, dp(3))
            item.setOnClickListener { if (i != current || subBack != null) { item.tick(); show(i) } }
            val ic = label(icon, 20f, C.ACCENT, true)
            ic.gravity = Gravity.CENTER
            val tx = label(name, 11f, C.SUB, true)
            tx.gravity = Gravity.CENTER
            item.addView(ic)
            item.addView(tx)
            bar.addView(item, LinearLayout.LayoutParams(0, WRAP, 1f))
            nav.add(ic to tx)
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, back)
        show(Store.int("tab", 0).coerceIn(0, tabs.size - 1))
    }

    fun show(i: Int) {
        onLeave?.invoke()
        onLeave = null
        subBack = null
        current = i
        Store.setInt("tab", i)
        val v: View = when (i) {
            0 -> CalcTab(this).build()
            1 -> SolveTab(this).build()
            2 -> GraphTab(this).build()
            3 -> ConvertTab(this).build()
            else -> PsoTab(this).build()
        }
        setPage(v)
        nav.forEachIndexed { j, (ic, tx) ->
            val on = j == i
            tx.setTextColor(if (on) C.TEXT else C.SUB)
            ic.alpha = if (on) 1f else 0.45f
            ic.scaleX = if (on) 1.15f else 1f
            ic.scaleY = if (on) 1.15f else 1f
        }
    }

    private fun setPage(v: View) {
        content.removeAllViews()
        content.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Opens [v] inside the current tab; the back key (or [close]) runs [onBack]. */
    fun openSub(v: View, onBack: () -> Unit) {
        setPage(v)
        subBack = onBack
    }

    override fun onResume() {
        super.onResume()
        back.isEnabled = true
    }

    override fun onDestroy() {
        onLeave?.invoke()
        super.onDestroy()
    }
}
