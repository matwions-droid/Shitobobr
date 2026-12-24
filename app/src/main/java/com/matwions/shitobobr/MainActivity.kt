package com.matwions.shitobobr

import android.app.Activity
import android.app.AlertDialog
import android.graphics.*
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.*
import kotlin.math.*
import kotlin.random.Random

class MainActivity : Activity() {
    private lateinit var game: BeaverView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        game = BeaverView()
        setContentView(game)
    }

    override fun onBackPressed() {
        showSettings()
    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 24, 42, 12)
        }
        fun addLabel(value: String) {
            panel.addView(TextView(this).apply {
                text = value; textSize = 15f; setTextColor(Color.rgb(55, 43, 35))
                setPadding(0, 18, 0, 6)
            })
        }
        fun addSlider(title: String, max: Int, initial: Int, suffix: String, changed: (Int) -> Unit) {
            addLabel("$title: $initial$suffix")
            val label = panel.getChildAt(panel.childCount - 1) as TextView
            panel.addView(SeekBar(this).apply {
                this.max = max
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seek: SeekBar?, value: Int, user: Boolean) {
                        label.text = "$title: $value$suffix"
                        changed(value)
                    }
                    override fun onStartTrackingTouch(seek: SeekBar?) {}
                    override fun onStopTrackingTouch(seek: SeekBar?) {}
                })
            })
        }
        addSlider("Кількість бобрів", 12, game.beaverCount, "", { game.beaverCount = kotlin.math.max(1, it); game.resetBeavers() })
        addSlider("Частота плям", 10, game.poopRate, " / 10", { game.poopRate = kotlin.math.max(1, it) })
        addSlider("Розмір плям", 100, game.stainSize, "%", { game.stainSize = kotlin.math.max(20, it) })
        addSlider("Швидкість бобрів", 10, game.beaverSpeed, " / 10", { game.beaverSpeed = kotlin.math.max(1, it) })
        val sounds = Switch(this).apply { text = "Звукові ефекти (скоро)"; isChecked = false; isEnabled = false }
        panel.addView(sounds)
        AlertDialog.Builder(this)
            .setTitle("⚙ Налаштування бобрової навали")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Готово", null)
            .setNeutralButton("Очистити все") { _, _ -> game.clearAll() }
            .show()
    }

    private data class Beaver(var x: Float, var y: Float, var vx: Float, var vy: Float, var phase: Float)
    private data class Stain(val x: Float, val y: Float, val radius: Float, val path: Path)

    inner class BeaverView : View(this) {
        private val beavers = mutableListOf<Beaver>()
        private val stains = mutableListOf<Stain>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val random = Random(System.currentTimeMillis())
        var beaverCount = 5
        var poopRate = 5
        var stainSize = 60
        var beaverSpeed = 5
        private var lastSpawn = 0L
        private var lastFrame = 0L
        private var cleaned = 0
        private var paused = false
        private val brown = Color.rgb(112, 67, 39)
        private val cream = Color.rgb(245, 218, 174)
        private val dark = Color.rgb(55, 35, 26)
        private val density = resources.displayMetrics.density
        private fun d(v: Float) = v * density

        init { isFocusable = true; resetBeavers() }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) resetBeavers()
        }

        fun resetBeavers() {
            beavers.clear()
            val maxX = (width - d(70f)).coerceAtLeast(d(1f))
            val minY = d(155f)
            val maxY = (height - d(100f)).coerceAtLeast(minY + d(1f))
            repeat(beaverCount.coerceIn(1, 12)) {
                beavers.add(Beaver(d(35f) + random.nextFloat() * maxX,
                    minY + random.nextFloat() * (maxY - minY),
                    (random.nextFloat() - .5f) * 3f, (random.nextFloat() - .5f) * 3f, random.nextFloat() * 6f))
            }
            invalidate()
        }
        fun clearAll() { cleaned += stains.size; stains.clear(); invalidate() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            val bg = LinearGradient(0f, 0f, w, h, intArrayOf(Color.rgb(255,246,231), Color.rgb(239,220,194)), null, Shader.TileMode.CLAMP)
            paint.shader = bg; canvas.drawRect(0f, 0f, w, h, paint); paint.shader = null
            drawHeader(canvas, w)
            val now = System.currentTimeMillis()
            val dt = if (lastFrame == 0L) 0.016f else ((now-lastFrame)/1000f).coerceIn(0f,.05f)
            lastFrame = now
            if (!paused) {
                val speed = beaverSpeed / 5f
                beavers.forEach {
                    it.x += it.vx * speed * d(42f) * dt
                    it.y += it.vy * speed * d(42f) * dt
                    if (it.x < d(35f) || it.x > w-d(35f)) it.vx *= -1
                    if (it.y < d(110f) || it.y > h-d(100f)) it.vy *= -1
                    it.phase += dt * 8
                    if (random.nextFloat() < .008f) { it.vx = (random.nextFloat()-.5f)*3f; it.vy=(random.nextFloat()-.5f)*3f }
                }
                if (now-lastSpawn > (2400L - poopRate*190L).coerceAtLeast(400L)) {
                    if (stains.size < 80) spawnStain(w,h)
                    lastSpawn = now
                }
            }
            stains.toList().forEach { drawStain(canvas, it) }
            beavers.forEach { drawBeaver(canvas, it) }
            drawBottom(canvas, w, h)
            if (!paused) postInvalidateOnAnimation()
        }

        private fun drawHeader(c: Canvas, w: Float) {
            paint.color = Color.WHITE; paint.alpha = 220
            c.drawRoundRect(d(16f), d(16f), w-d(16f), d(92f), d(22f), d(22f), paint)
            paint.alpha = 255; paint.color = dark; paint.textSize = d(23f); paint.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            c.drawText("SHITOBOBR", d(34f), d(48f), paint)
            paint.textSize = d(11f); paint.typeface = Typeface.DEFAULT_BOLD; paint.color = brown
            c.drawText("БОБРОВА НАВАЛА", d(36f), d(69f), paint)
            paint.textAlign = Paint.Align.RIGHT; paint.textSize = d(13f); paint.color = dark
            c.drawText("🧽 $cleaned", w-d(76f), d(51f), paint); paint.textAlign = Paint.Align.LEFT
            paint.color = brown; c.drawCircle(w-d(39f), d(49f), d(17f), paint)
            paint.color = Color.WHITE; paint.textSize = d(18f); paint.textAlign = Paint.Align.CENTER
            c.drawText("⚙", w-d(39f), d(55f), paint); paint.textAlign = Paint.Align.LEFT
            paint.color = Color.rgb(255,255,255); c.drawRoundRect(w-d(112f), d(101f), w-d(16f), d(139f), d(14f), d(14f), paint)
            paint.color = dark; paint.textSize = d(12f); paint.textAlign = Paint.Align.CENTER
            c.drawText(if (paused) "▶ ПРОДОВЖИТИ" else "Ⅱ ПАУЗА", w-d(64f), d(125f), paint); paint.textAlign = Paint.Align.LEFT
        }

        private fun drawStain(c: Canvas, s: Stain) {
            paint.color = Color.rgb(91, 48, 27); paint.alpha = 35
            c.drawOval(s.x-s.radius*.9f, s.y+s.radius*.55f, s.x+s.radius*.9f, s.y+s.radius*.9f, paint)
            paint.alpha = 255; paint.color = Color.rgb(104, 57, 31); c.drawPath(s.path, paint)
            paint.color = Color.rgb(139, 82, 48); paint.alpha = 150
            c.drawCircle(s.x-s.radius*.25f, s.y-s.radius*.18f, s.radius*.22f, paint)
            paint.alpha = 255
        }

        private fun spawnStain(w: Float, h: Float) {
            val x = d(24f) + random.nextFloat()*(w-d(48f))
            val y = d(155f) + random.nextFloat()*(h-d(260f)).coerceAtLeast(1f)
            val r = d((18f + random.nextFloat()*27f) * stainSize / 60f)
            val path = Path()
            val points = 11
            for (i in 0 until points) {
                val a = i * 2 * Math.PI / points
                val wobble = .65f + random.nextFloat()*.55f
                val px = x + cos(a).toFloat()*r*wobble
                val py = y + sin(a).toFloat()*r*wobble*.72f
                if (i == 0) path.moveTo(px,py) else path.quadTo(x+(px-x)*.55f, y+(py-y)*.55f, px,py)
            }
            path.close()
            stains.add(Stain(x,y,r,path))
        }

        private fun drawBeaver(c: Canvas, b: Beaver) {
            val x=b.x; val y=b.y; val s=d(1f)
            c.save(); c.translate(x,y); c.rotate(b.vx*5f)
            paint.color = Color.rgb(72,43,29)
            c.drawOval(-d(23f), d(11f), d(26f), d(31f), paint)
            paint.color = brown; c.drawOval(-d(22f), -d(19f), d(22f), d(20f), paint)
            paint.color = cream; c.drawOval(-d(12f), d(-2f), d(13f), d(16f), paint)
            paint.color = brown; c.drawCircle(-d(13f),-d(17f),d(8f),paint); c.drawCircle(d(13f),-d(17f),d(8f),paint)
            paint.color = cream; c.drawCircle(-d(13f),-d(17f),d(4f),paint); c.drawCircle(d(13f),-d(17f),d(4f),paint)
            paint.color = Color.WHITE; c.drawCircle(-d(7f),-d(5f),d(5f),paint); c.drawCircle(d(7f),-d(5f),d(5f),paint)
            paint.color = Color.BLACK; c.drawCircle(-d(6f),-d(5f),d(2f),paint); c.drawCircle(d(8f),-d(5f),d(2f),paint)
            paint.color = Color.rgb(45,28,20); c.drawOval(-d(4f),d(1f),d(4f),d(7f),paint)
            paint.color = cream; c.drawRoundRect(-d(7f),d(7f),-d(1f),d(12f),d(2f),d(2f),paint); c.drawRoundRect(d(1f),d(7f),d(7f),d(12f),d(2f),d(2f),paint)
            c.restore()
        }

        private fun drawBottom(c: Canvas, w: Float, h: Float) {
            paint.color = Color.WHITE; paint.alpha=235
            c.drawRoundRect(d(16f),h-d(78f),w-d(16f),h-d(16f),d(22f),d(22f),paint); paint.alpha=255
            paint.color=dark; paint.textSize=d(12f); paint.typeface=Typeface.DEFAULT_BOLD
            c.drawText("ПРОВЕДИ ПАЛЬЦЕМ, ЩОБ ПРИБРАТИ БРУД",d(30f),h-d(42f),paint)
            paint.color=brown; paint.textSize=d(10f); paint.typeface=Typeface.DEFAULT
            c.drawText("Торкнись ⚙ у верхньому куті для налаштувань",d(30f),h-d(25f),paint)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val x=e.x; val y=e.y
            when(e.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    if (y < d(145f) && x > width-d(130f)) {
                        if (e.action == MotionEvent.ACTION_DOWN) paused = !paused
                    } else if (y < d(100f) && x < d(180f)) {
                        if (e.action == MotionEvent.ACTION_DOWN) showSettings()
                    } else {
                        val before=stains.size
                        stains.removeAll { hypot((it.x-x).toDouble(), (it.y-y).toDouble()) < it.radius+d(28f) }
                        cleaned += before-stains.size
                    }
                    invalidate(); return true
                }
                MotionEvent.ACTION_UP -> { performClick(); return true }
            }
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }
    }
}
