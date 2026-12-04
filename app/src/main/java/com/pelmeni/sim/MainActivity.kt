package com.pelmeni.sim

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.Gravity
import android.view.MotionEvent
import android.widget.*
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val st = GameState()
    private val sfx = SoundFx()
    private val handler = Handler(Looper.getMainLooper())
    private var lastStirSfx = 0L
    private var lastSplashSfx = 0L
    private var bestScore = 0

    private lateinit var potView: PotGLView
    private lateinit var tempTv: TextView
    private lateinit var timeTv: TextView
    private lateinit var bestTv: TextView
    private lateinit var alertTv: TextView
    private lateinit var waterBar: ProgressBar
    private lateinit var foamBar: ProgressBar
    private lateinit var stickBar: ProgressBar
    private lateinit var heatBtns: List<Button>
    private lateinit var saltBtn: Button
    private lateinit var spiceBtn: Button
    private lateinit var dropBtn: Button
    private lateinit var serveBtn: Button

    private val uiTick = object : Runnable {
        override fun run() {
            synchronized(st) { syncUi() }
            handler.postDelayed(this, 60L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF141418.toInt()
        window.navigationBarColor = 0xFF141418.toInt()
        bestScore = getSharedPreferences("pelmeni", MODE_PRIVATE).getInt("best", 0)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF141418.toInt())
            setPadding(dp(12), dp(10), dp(12), dp(14))
        }

        // Верхняя панель HUD
        val hud = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tempTv = addStatCard(hud, "ВОДА", "20°C")
        timeTv = addStatCard(hud, "ВАРКА", "00:00")
        bestTv = addStatCard(hud, "РЕКОРД", "$bestScore")

        val camBtn = Button(this).apply {
            text = "🎥"; textSize = 15f; setTextColor(Color.WHITE)
            background = box(0xFF1F2028.toInt(), 12, 0xFF2D2F3A.toInt())
            setPadding(0, 0, 0, 0)
            setOnClickListener { potView.nextCameraPreset(); sfx.click() }
        }
        hud.addView(camBtn, LinearLayout.LayoutParams(dp(42), dp(48)).apply { rightMargin = dp(5) })

        val muteBtn = Button(this).apply {
            text = "🔊"; textSize = 15f; setTextColor(Color.WHITE)
            background = box(0xFF1F2028.toInt(), 12, 0xFF2D2F3A.toInt())
            setPadding(0, 0, 0, 0)
            setOnClickListener { sfx.muted = !sfx.muted; text = if (sfx.muted) "🔇" else "🔊" }
        }
        hud.addView(muteBtn, LinearLayout.LayoutParams(dp(42), dp(48)))
        root.addView(hud)

        // Строка подсказок
        alertTv = TextView(this).apply {
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = box(0xFF1B1C23.toInt(), 10)
        }
        root.addView(alertTv, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // 3D-сцена кухни и кастрюли
        potView = PotGLView(this, st).apply {
            onBubble = { sfx.bubble() }
            onBoilOver = { sfx.boilOver(); vib(70) }
            onBurn = { sfx.fail(); vib(200); runOnUiThread { showBurnDialog() } }
            onSplash = {
                val now = System.currentTimeMillis()
                if (now - lastSplashSfx > 90L) { sfx.splash(); vib(20); lastSplashSfx = now }
            }
            onStir = {
                val now = System.currentTimeMillis()
                if (now - lastStirSfx > 140L) { sfx.stir(); lastStirSfx = now }
            }
        }
        root.addView(potView, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })

        // Индикаторы
        val barsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        waterBar = addMiniBar(barsRow, "Вода", 0xFF38BDF8.toInt())
        foamBar = addMiniBar(barsRow, "Пена", 0xFFF8FAFC.toInt())
        stickBar = addMiniBar(barsRow, "Прилип.", 0xFFF59E0B.toInt())
        root.addView(barsRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // Конфорка
        val heatRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = box(0xFF1B1C24.toInt(), 12, 0xFF2B2D38.toInt())
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val labels = listOf("Выкл", "Слабый", "Средний", "Макс 🔥")
        heatBtns = labels.mapIndexed { idx, txt ->
            Button(this).apply {
                text = txt; isAllCaps = false; textSize = 12f
                setPadding(0, dp(8), 0, dp(8)); minHeight = 0; minimumHeight = 0
                setOnClickListener {
                    synchronized(st) { st.heat = idx }
                    sfx.click(); vib(15); updateHeatUi()
                }
            }.also { heatRow.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) }) }
        }
        root.addView(heatRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // Действия (Вода и Пачка работают по нажатию и удержанию)
        val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val waterBtn = makeActBtn("💧\nВода").apply {
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        potView.pouringWater = true
                        synchronized(st) { st.addWater(6f) }
                        sfx.stir(); vib(15); true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { potView.pouringWater = false; true }
                    else -> false
                }
            }
        }
        saltBtn = makeActBtn("🧂\nСоль").apply {
            setOnClickListener {
                val cnt = synchronized(st) { st.addSalt(); st.salt }
                sfx.salt(); vib(15); text = "🧂\nСоль ($cnt)"
            }
        }
        spiceBtn = makeActBtn("🌿\nСпеции").apply {
            setOnClickListener {
                val ok = synchronized(st) { st.addSpices() }
                if (ok) { sfx.salt(); vib(20); isEnabled = false; alpha = 0.4f }
            }
        }
        dropBtn = makeActBtn("🥟\nПачка").apply {
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val (wOk, capOk) = synchronized(st) { (st.water >= 15f) to (st.totalAdded < 26) }
                        when {
                            !wOk -> { sfx.click(); Toast.makeText(this@MainActivity, "Сначала налей воду!", Toast.LENGTH_SHORT).show() }
                            !capOk -> { sfx.click(); Toast.makeText(this@MainActivity, "Максимум 26 пельменей!", Toast.LENGTH_SHORT).show() }
                            else -> {
                                potView.pouringPelmeni = true
                                synchronized(st) { st.spawnPelmen() }
                                vib(15)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { potView.pouringPelmeni = false; true }
                    else -> false
                }
            }
        }
        listOf(waterBtn, saltBtn, spiceBtn, dropBtn).forEach {
            actRow.addView(it, LinearLayout.LayoutParams(0, dp(56), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(actRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // Кнопка подачи
        serveBtn = Button(this).apply {
            text = "🥄 Выловить и подать"; isAllCaps = false; textSize = 15f
            setTypeface(null, Typeface.BOLD); setTextColor(0xFF06210F.toInt())
            background = box(0xFF22C55E.toInt(), 14)
            setOnClickListener {
                val canServe = synchronized(st) {
                    if (!st.finished && st.pelmeni.isNotEmpty()) { st.finished = true; true } else false
                }
                if (canServe) {
                    potView.pouringWater = false; potView.pouringPelmeni = false
                    sfx.click(); vib(25); showSauceDialog()
                }
            }
        }
        root.addView(serveBtn, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })

        setContentView(root)
        restartGame()
    }

    private fun restartGame() {
        synchronized(st) { st.reset() }
        potView.pouringWater = false
        potView.pouringPelmeni = false
        saltBtn.text = "🧂\nСоль"
        dropBtn.text = "🥟\nПачка"
        spiceBtn.isEnabled = true; spiceBtn.alpha = 1f
        serveBtn.isEnabled = false; serveBtn.alpha = 0.35f
        updateHeatUi(); synchronized(st) { syncUi() }
    }

    private fun updateHeatUi() {
        val bg = intArrayOf(0xFF303341.toInt(), 0xFFB45309.toInt(), 0xFFEA580C.toInt(), 0xFFDC2626.toInt())
        val h = synchronized(st) { st.heat }
        heatBtns.forEachIndexed { i, b ->
            val on = i == h
            b.background = box(if (on) bg[i] else Color.TRANSPARENT, 9)
            b.setTextColor(if (on) Color.WHITE else 0xFF9CA0B0.toInt())
        }
    }

    private fun syncUi() {
        tempTv.text = "${st.temp.roundToInt()}°C"
        tempTv.setTextColor(when { st.temp >= 95f -> 0xFFF87171.toInt(); st.temp >= 60f -> 0xFFFBBF24.toInt(); else -> 0xFF38BDF8.toInt() })
        val sec = st.cookTime.toInt()
        timeTv.text = "%02d:%02d".format(sec / 60, sec % 60)

        waterBar.progress = st.water.roundToInt().coerceIn(0, 100)
        foamBar.progress = st.foam.roundToInt().coerceIn(0, 100)
        stickBar.progress = (st.avgStick() * 100f).roundToInt().coerceIn(0, 100)

        dropBtn.text = if (st.totalAdded > 0) "🥟\nПачка (${st.totalAdded})" else "🥟\nПачка"
        val canServe = !st.finished && st.pelmeni.isNotEmpty()
        serveBtn.isEnabled = canServe
        serveBtn.alpha = if (canServe) 1f else 0.35f

        val (msg, lvl) = st.status()
        alertTv.text = msg
        val (bg, fg) = when (lvl) {
            1 -> 0x33F59E0B to 0xFFFBBF24.toInt()
            2 -> 0x44EF4444 to 0xFFF87171.toInt()
            3 -> 0x3322C55E to 0xFF4ADE80.toInt()
            else -> 0xFF1B1C23.toInt() to 0xFFA8ABB8.toInt()
        }
        alertTv.background = box(bg, 10)
        alertTv.setTextColor(fg)
    }

    private fun showSauceDialog() {
        val sauces = arrayOf("🥛 Сметана", "🥚 Майонез", "🧈 Сливочное масло", "🌶️ Уксус и перец", "🍽️ Без соуса")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("🥟 Выбери заправку")
            .setCancelable(false)
            .setItems(sauces) { _, i -> showResult(sauces[i]) }
            .show()
    }

    private fun showResult(sauce: String) {
        val r = synchronized(st) { st.evaluate() }
        if (r.score > bestScore) {
            bestScore = r.score
            bestTv.text = "$bestScore"
            getSharedPreferences("pelmeni", MODE_PRIVATE).edit().putInt("best", bestScore).apply()
        }
        if (r.score >= 60) sfx.win() else sfx.fail()
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("${r.score}/100 — ${r.rank}")
            .setMessage("Подача: $sauce\n\n" + r.notes.joinToString("\n"))
            .setCancelable(false)
            .setPositiveButton("Варить ещё") { _, _ -> sfx.click(); restartGame() }
            .show()
    }

    private fun showBurnDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("🔥 Кастрюля сгорела!")
            .setMessage("Ты грел пустую кастрюлю без воды. Сначала налей воду, потом включай плиту.")
            .setCancelable(false)
            .setPositiveButton("Заново") { _, _ -> sfx.click(); restartGame() }
            .show()
    }

    private fun addStatCard(parent: LinearLayout, label: String, initVal: String): TextView {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = box(0xFF1F2028.toInt(), 12, 0xFF2D2F3A.toInt())
            setPadding(dp(4), dp(5), dp(4), dp(5))
        }
        card.addView(TextView(this).apply { text = label; textSize = 9.5f; setTextColor(0xFF9A9DAE.toInt()); gravity = Gravity.CENTER })
        val v = TextView(this).apply { text = initVal; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        card.addView(v)
        parent.addView(card, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        return v
    }

    private fun addMiniBar(parent: LinearLayout, label: String, color: Int): ProgressBar {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(0xFF1B1C24.toInt(), 8, 0xFF2A2C38.toInt())
            setPadding(dp(7), dp(4), dp(7), dp(5))
        }
        wrap.addView(TextView(this).apply { text = label; textSize = 10f; setTextColor(0xFFB7BAC9.toInt()) })
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(color)
            progressBackgroundTintList = ColorStateList.valueOf(0xFF2C2F3B.toInt())
        }
        wrap.addView(bar, LinearLayout.LayoutParams(-1, dp(10)))
        parent.addView(wrap, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        return bar
    }

    private fun makeActBtn(label: String) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 11.5f; setTextColor(Color.WHITE)
        background = box(0xFF21232E.toInt(), 12, 0xFF303342.toInt())
        setPadding(dp(2), dp(4), dp(2), dp(4))
    }

    private fun box(color: Int, rDp: Int, strokeCol: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(rDp).toFloat()
        if (strokeCol != null) setStroke(dp(1), strokeCol)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    @Suppress("DEPRECATION")
    private fun vib(ms: Long) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            else v.vibrate(ms)
        } catch (_: Exception) {}
    }

    override fun onResume() { super.onResume(); potView.onResume(); handler.post(uiTick) }
    override fun onPause() {
        super.onPause()
        potView.pouringWater = false
        potView.pouringPelmeni = false
        potView.onPause()
        handler.removeCallbacks(uiTick)
    }
    override fun onDestroy() { super.onDestroy(); sfx.release() }
}
