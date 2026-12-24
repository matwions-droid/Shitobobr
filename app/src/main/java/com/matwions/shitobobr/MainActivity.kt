package com.matwions.shitobobr

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlin.math.*
import kotlin.random.Random

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("beaver_settings", MODE_PRIVATE) }
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(250, 241, 226))
        }
        val title = TextView(this).apply {
            text = "🦫 SHITOBOBR"
            textSize = 30f
            setTextColor(Color.rgb(75, 43, 27))
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }
        root.addView(title)
        root.addView(TextView(this).apply {
            text = "Бобри тепер живуть поверх твоїх додатків."
            textSize = 15f
            setTextColor(Color.rgb(110, 79, 57))
            setPadding(0, 8, 0, 22)
        })
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(75, 43, 27))
            setPadding(14, 14, 14, 14)
            background = rounded(Color.WHITE, 18)
        }
        root.addView(status)
        val start = button("▶  ЗАПУСТИТИ БОБРІВ") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                Toast.makeText(this, "Дозволь показ поверх інших програм, а потім натисни запуск ще раз.", Toast.LENGTH_LONG).show()
            } else {
                val i = Intent(this, BeaverOverlayService::class.java).setAction(BeaverOverlayService.ACTION_START)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                updateStatus()
            }
        }
        root.addView(start, matchWrap(0, 18))
        root.addView(button("■  ЗУПИНИТИ БОБРІВ") {
            stopService(Intent(this, BeaverOverlayService::class.java))
            updateStatus()
        }, matchWrap(0, 10))

        root.addView(section("НАЛАШТУВАННЯ БОБРІВ"))
        addSlider(root, "Кількість бобрів", 1, 12, "count", 5)
        addSlider(root, "Частота появи плям", 1, 10, "rate", 5)
        addSlider(root, "Розмір плям", 20, 120, "size", 60, "%")
        addSlider(root, "Швидкість бобрів", 1, 10, "speed", 5)
        root.addView(TextView(this).apply {
            text = "Як користуватися: запусти бобрів. Маленька плаваюча кнопка 🧽 перемикає режим прибирання. У звичайному режимі торкання проходять до твоїх додатків."
            textSize = 13f
            setTextColor(Color.rgb(100, 75, 56))
            setPadding(4, 18, 4, 8)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        updateStatus()
    }

    private fun updateStatus() {
        val allowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
        status.text = if (allowed) "Дозвіл поверх інших програм: є ✓\nНатисни запуск, щоб бобри з'явилися поверх екрана."
            else "Потрібен дозвіл «Показ поверх інших програм»."
    }

    private fun addSlider(root: LinearLayout, label: String, min: Int, max: Int, key: String, default: Int, suffix: String = "") {
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val value = TextView(this).apply {
            textSize = 14f; setTextColor(Color.rgb(75,43,27)); minWidth = 150
        }
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (prefs.getInt(key, default) - min).coerceIn(0, max-min)
        }
        fun show(v: Int) { value.text = "$label: $v$suffix" }
        show(seek.progress + min)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                val v = p + min; show(v)
                if (user) prefs.edit().putInt(key, v).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        line.addView(value, LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(seek, LinearLayout.LayoutParams(0, -2, 1.2f))
        root.addView(line)
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(142, 87, 49)); setPadding(2, 24, 2, 8)
    }

    private fun button(text: String, action: () -> Unit) = TextView(this).apply {
        this.text = text; textSize = 15f; gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); setPadding(16, 17, 16, 17)
        background = rounded(Color.rgb(133, 78, 43), 18)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat()
    }

    private fun matchWrap(bottom: Int, top: Int) = LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = top; bottomMargin = bottom
    }

    override fun onResume() { super.onResume(); if (::status.isInitialized) updateStatus() }
}

class BeaverOverlayService : Service() {
    companion object {
        const val ACTION_START = "com.matwions.shitobobr.START"
        private const val CHANNEL = "beaver_overlay"
        private const val NOTIFICATION_ID = 41
    }
    private lateinit var wm: WindowManager
    private var scene: BeaverScene? = null
    private var bubble: TextView? = null
    private var sceneParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var cleanMode = false

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotification()
        startForeground(NOTIFICATION_ID, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (scene == null) showOverlay()
        return START_STICKY
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Бобри на екрані", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification {
        val stop = PendingIntent.getService(this, 1,
            Intent(this, BeaverOverlayService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("SHITOBOBR працює")
            .setContentText("Бобри бігають поверх інших програм")
            .addAction(android.R.drawable.ic_media_pause, "Зупинити", stop)
            .setOngoing(true).build()
    }

    private fun showOverlay() {
        val density = resources.displayMetrics.density
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE
        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val params = WindowManager.LayoutParams(width, height, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        params.alpha = 1f
        params.gravity = Gravity.TOP or Gravity.START
        sceneParams = params
        scene = BeaverScene(this).also { wm.addView(it, params) }

        val b = TextView(this).apply {
            text = "🧽"; textSize = 25f; gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.rgb(132, 76, 43)); cornerRadius = 28f
                setStroke((2*density).toInt(), Color.WHITE)
            }
            elevation = 12f * density
        }
        val bp = WindowManager.LayoutParams((58*density).toInt(), (58*density).toInt(), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        bp.gravity = Gravity.TOP or Gravity.END
        bp.x = (12*density).toInt(); bp.y = (190*density).toInt()
        bubbleParams = bp
        b.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX=e.rawX; downY=e.rawY; startX=bp.x; startY=bp.y; dragged=false; return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx=(e.rawX-downX).toInt(); val dy=(e.rawY-downY).toInt()
                        if (abs(dx)+abs(dy)>8) dragged=true
                        bp.x=(startX-dx).coerceAtLeast(0); bp.y=(startY+dy).coerceAtLeast(0)
                        wm.updateViewLayout(b,bp); return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!dragged) toggleCleanMode()
                        return true
                    }
                }
                return true
            }
        })
        bubble = b
        wm.addView(b, bp)
    }

    private fun toggleCleanMode() {
        cleanMode = !cleanMode
        val p = sceneParams ?: return
        if (cleanMode) {
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            bubble?.text = "✓"
        } else {
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            bubble?.text = "🧽"
        }
        scene?.let { wm.updateViewLayout(it, p) }
    }

    override fun onDestroy() {
        try { scene?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { bubble?.let { wm.removeView(it) } } catch (_: Exception) {}
        scene = null; bubble = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

private data class Beaver(var x: Float, var y: Float, var vx: Float, var vy: Float, var phase: Float)
private data class Mess(val x: Float, val y: Float, val radius: Float, val path: Path)

class BeaverScene(context: Context) : View(context) {
    private val prefs = context.getSharedPreferences("beaver_settings", Context.MODE_PRIVATE)
    private val random = Random(System.currentTimeMillis())
    private val beavers = mutableListOf<Beaver>()
    private val messes = mutableListOf<Mess>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var lastFrame = 0L
    private var lastMess = 0L
    private fun d(v: Float) = v*density

    init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }

    private fun setupIfNeeded(w: Float, h: Float) {
        if (beavers.isNotEmpty()) return
        val count = prefs.getInt("count",5).coerceIn(1,12)
        repeat(count) {
            beavers.add(Beaver(d(35f)+random.nextFloat()*(w-d(70f)).coerceAtLeast(1f),
                d(100f)+random.nextFloat()*(h-d(180f)).coerceAtLeast(1f),
                (random.nextFloat()-.5f)*2.8f,(random.nextFloat()-.5f)*2.2f,random.nextFloat()*6f))
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w=width.toFloat(); val h=height.toFloat()
        setupIfNeeded(w,h)
        val now=System.currentTimeMillis()
        val dt=if(lastFrame==0L) .016f else ((now-lastFrame)/1000f).coerceIn(0f,.05f)
        lastFrame=now
        val speed=prefs.getInt("speed",5)/5f
        beavers.forEach { b ->
            b.x+=b.vx*speed*d(48f)*dt; b.y+=b.vy*speed*d(48f)*dt
            if(b.x<d(30f)||b.x>w-d(30f)) b.vx *= -1
            if(b.y<d(40f)||b.y>h-d(45f)) b.vy *= -1
            b.phase+=dt*10f
            if(random.nextFloat()<.012f) { b.vx=(random.nextFloat()-.5f)*2.8f; b.vy=(random.nextFloat()-.5f)*2.2f }
        }
        // Заповнюємо весь екран приблизно за хвилину: кілька плям за короткий інтервал.
        if(now-lastMess>=220L && messes.size<720) {
            repeat(2) {
                val x=d(10f)+random.nextFloat()*(w-d(20f)).coerceAtLeast(1f)
                val y=d(12f)+random.nextFloat()*(h-d(24f)).coerceAtLeast(1f)
                spawnMess(x,y)
            }
            lastMess=now
        }
        messes.toList().forEach { drawMess(c,it) }
        beavers.forEach { drawBeaver(c,it) }
        postInvalidateOnAnimation()
    }

    private fun spawnMess(x:Float,y:Float) {
        val r=d((13f+random.nextFloat()*17f)*prefs.getInt("size",60)/60f)
        val path=Path()
        for(i in 0 until 10) {
            val a=i*2*Math.PI/10
            val wobble=.65f+random.nextFloat()*.55f
            val px=x+cos(a).toFloat()*r*wobble
            val py=y+sin(a).toFloat()*r*wobble*.7f
            if(i==0) path.moveTo(px,py) else path.quadTo(x+(px-x)*.55f,y+(py-y)*.55f,px,py)
        }
        path.close(); messes.add(Mess(x,y,r,path))
    }

    private fun drawMess(c:Canvas,m:Mess) {
        p.alpha=255
        p.color=Color.rgb(94,48,27); c.drawPath(m.path,p)
        p.color=Color.rgb(151,91,53)
        c.drawCircle(m.x-m.radius*.2f,m.y-m.radius*.2f,m.radius*.2f,p)
        p.alpha=255
    }

    private fun drawBeaver(c:Canvas,b:Beaver) {
        p.alpha=255
        c.save(); c.translate(b.x,b.y); c.rotate(b.vx*8f)
        p.color=Color.rgb(68,40,27); c.drawOval(-d(21f),d(8f),d(25f),d(26f),p)
        p.color=Color.rgb(132,78,43); c.drawOval(-d(19f),-d(17f),d(20f),d(17f),p)
        p.color=Color.rgb(244,215,172); c.drawOval(-d(11f),-d(1f),d(12f),d(13f),p)
        p.color=Color.rgb(132,78,43); c.drawCircle(-d(12f),-d(15f),d(7f),p); c.drawCircle(d(12f),-d(15f),d(7f),p)
        p.color=Color.rgb(245,220,184); c.drawCircle(-d(12f),-d(15f),d(3.5f),p); c.drawCircle(d(12f),-d(15f),d(3.5f),p)
        p.color=Color.WHITE; c.drawCircle(-d(6f),-d(5f),d(4.5f),p); c.drawCircle(d(6f),-d(5f),d(4.5f),p)
        p.color=Color.BLACK; c.drawCircle(-d(5f),-d(5f),d(2f),p); c.drawCircle(d(7f),-d(5f),d(2f),p)
        p.color=Color.rgb(50,28,18); c.drawOval(-d(4f),d(1f),d(4f),d(6f),p)
        c.restore()
    }

    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(e.action==MotionEvent.ACTION_DOWN||e.action==MotionEvent.ACTION_MOVE) {
            val before=messes.size
            messes.removeAll { hypot((it.x-e.x).toDouble(),(it.y-e.y).toDouble())<it.radius+d(30f) }
            if(before!=messes.size) invalidate()
            return true
        }
        return true
    }
}
