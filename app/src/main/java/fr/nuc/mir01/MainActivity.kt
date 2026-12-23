package fr.nuc.mir01

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private lateinit var power: TextView
    private lateinit var temp: TextView
    private lateinit var field: TextView
    private lateinit var stability: TextView
    private lateinit var energy: TextView
    private var running = false
    private var targetPower = 0.0
    private val handler = Handler(Looper.getMainLooper())
    private var phase = 0.0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 20)
        window.navigationBarColor = Color.rgb(8, 13, 20)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(8,13,20)); setPadding(16,12,16,12) }
        val header = TextView(this).apply { text = "N U C   /   MIR-01     •     SYSTEM CONTROL"; setTextColor(Color.rgb(110,190,220)); textSize = 13f; gravity = Gravity.CENTER_VERTICAL; letterSpacing = .08f }
        root.addView(header, LinearLayout.LayoutParams(-1,48))
        status = label("SYSTÈME À L’ARRÊT  /  SIMULATION")
        root.addView(status)
        reactor = ReactorView(this)
        root.addView(reactor, LinearLayout.LayoutParams(-1,0,1f))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0,8,0,8) }
        controls.addView(button("DÉMARRER") { running = true; status.text = "ALLUMAGE EN COURS"; status.setTextColor(Color.rgb(255,100,80)) })
        controls.addView(button("ARRÊT") { running = false; targetPower = 0.0; status.text = "ARRÊT DU RÉACTEUR"; status.setTextColor(Color.LTGRAY) })
        root.addView(controls)
        root.addView(label("PUISSANCE SIMULÉE"))
        val seek = SeekBar(this).apply { max = 100; progress = 35; setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { targetPower = p / 100.0 }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        }) }
        root.addView(seek)
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,8,0,0) }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        power = metric("PUISSANCE", "0.0 GW")
        temp = metric("TEMP. CŒUR", "25 K")
        row1.addView(power, LinearLayout.LayoutParams(0,72,1f)); row1.addView(temp, LinearLayout.LayoutParams(0,72,1f))
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        field = metric("CHAMP MAGNÉTIQUE", "0.0 T")
        stability = metric("STABILITÉ PLASMA", "100 %")
        row2.addView(field, LinearLayout.LayoutParams(0,72,1f)); row2.addView(stability, LinearLayout.LayoutParams(0,72,1f))
        energy = metric("ÉNERGIE PARTICULES", "0 MeV")
        grid.addView(row1); grid.addView(row2); grid.addView(energy)
        root.addView(grid)
        val disclaimer = TextView(this).apply { text = "MIR-01 : modèle fictif. Toutes les valeurs sont des données de démonstration, sans validité physique ou nucléaire."; setTextColor(Color.rgb(130,145,160)); textSize = 10f; setPadding(0,8,0,4) }
        root.addView(disclaimer)
        setContentView(root)
        handler.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            phase += 0.035
            val p = if (running) targetPower else 0.0
            reactor.setState(p, phase)
            power.text = String.format(java.util.Locale.US, "%.2f GW", p * 4.8)
            temp.text = String.format(java.util.Locale.US, "%.0f K", 25 + p * 820 + kotlin.math.sin(phase) * p * 8)
            field.text = String.format(java.util.Locale.US, "%.1f T", 0.5 + p * 11.5)
            stability.text = String.format(java.util.Locale.US, "%.1f %%", (99.5 - p * 8 + kotlin.math.sin(phase * 2) * 0.4).coerceIn(0.0,100.0))
            energy.text = String.format(java.util.Locale.US, "%.1f MeV", p * 14.7)
            if (running && p > 0) { status.text = if (p > .8) "PUISSANCE ÉLEVÉE  /  SURVEILLANCE" else "RÉACTEUR EN RÉGIME  /  NOMINAL"; status.setTextColor(Color.rgb(80,210,160)) }
            handler.postDelayed(this, 250)
        }
    }

    private fun label(s: String) = TextView(this).apply { text = s; setTextColor(Color.rgb(170,190,205)); textSize = 11f; setPadding(0,5,0,5) }
    private fun metric(title: String, value: String) = TextView(this).apply { text = "$title\n$value"; setTextColor(Color.rgb(100,210,230)); textSize = 13f; setPadding(10,8,4,4); setBackgroundColor(Color.rgb(17,27,39)) }
    private fun button(t: String, action: () -> Unit) = Button(this).apply { text = t; textSize = 11f; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(35,58,78)); setOnClickListener { action() } }
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
}

class ReactorView(context: android.content.Context) : View(context) {
    private val paint = android.graphics.Paint(3)
    private var power = 0.0
    private var phase = 0.0
    private var rotation = 0f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f
    fun setState(p: Double, ph: Double) { power = p; phase = ph; invalidate() }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { lastX = e.x; lastY = e.y; return true }
            MotionEvent.ACTION_MOVE -> { rotation += (e.x-lastX)*0.7f; zoom = (zoom + (lastY-e.y)*0.004f).coerceIn(.65f,1.5f); lastX=e.x; lastY=e.y; invalidate(); return true }
        }
        return true
    }
    override fun onDraw(c: android.graphics.Canvas) {
        super.onDraw(c)
        val cx=width/2f; val cy=height/2f
        c.drawColor(Color.rgb(8,13,20))
        paint.style=android.graphics.Paint.Style.STROKE; paint.strokeWidth=1f; paint.color=Color.rgb(35,65,82)
        for (i in 0..8) c.drawCircle(cx,cy,45f+i*23f,paint)
        val rot=Math.toRadians(rotation.toDouble()); val co=kotlin.math.cos(rot).toFloat(); val si=kotlin.math.sin(rot).toFloat()
        fun pt(x:Float,y:Float,z:Float): android.graphics.PointF {
            val xx=x*co-z*si; val zz=x*si+z*co
            val perspective=1f/(1f+zz*.0015f)
            return android.graphics.PointF(cx+xx*zoom*perspective,cy+(y+zz*.35f)*zoom*perspective)
        }
        fun line(a:FloatArray,b:FloatArray,color:Int,w:Float) { val p=pt(a[0],a[1],a[2]); val q=pt(b[0],b[1],b[2]); paint.color=color; paint.strokeWidth=w; c.drawLine(p.x,p.y,q.x,q.y,paint) }
        val steel=Color.rgb(130,155,170); val blue=Color.rgb(40,160,220); val red=Color.rgb(225,75,65)
        for (z in listOf(-75f,-35f,35f,75f)) {
            for (i in 0 until 24) {
                val a=i*Math.PI/12; val b=(i+1)*Math.PI/12
                line(floatArrayOf((115*kotlin.math.cos(a)).toFloat(),(115*kotlin.math.sin(a)).toFloat(),z),floatArrayOf((115*kotlin.math.cos(b)).toFloat(),(115*kotlin.math.sin(b)).toFloat(),z),steel,3f)
            }
        }
        for (i in 0 until 12) {
            val a=i*Math.PI/6
            val x=(115*kotlin.math.cos(a)).toFloat(); val y=(115*kotlin.math.sin(a)).toFloat()
            line(floatArrayOf(x,y,-75f),floatArrayOf(x,y,75f),steel,5f)
        }
        for (ring in 0..2) {
            val radius=45f+ring*17f
            for (i in 0 until 48) {
                val a=i*Math.PI/24+phase*(.25+ring*.12)
                val b=(i+1)*Math.PI/24+phase*(.25+ring*.12)
                val r1=pt((radius*kotlin.math.cos(a)).toFloat(),(radius*kotlin.math.sin(a)).toFloat(),0f)
                val r2=pt((radius*kotlin.math.cos(b)).toFloat(),(radius*kotlin.math.sin(b)).toFloat(),0f)
                paint.color=if (power>.01) blue else Color.rgb(55,80,92); paint.strokeWidth=if(ring==1) 4f else 2f
                c.drawLine(r1.x,r1.y,r2.x,r2.y,paint)
            }
        }
        paint.style=android.graphics.Paint.Style.FILL
        paint.color=Color.argb((50+power*130).toInt().coerceIn(0,180),40,160,230)
        c.drawCircle(cx,cy,28f+power.toFloat()*12f,paint)
        paint.color=Color.WHITE; paint.textSize=12f
        c.drawText("MIR-01 / CHAMBRE DE CONFINEMENT",16f,22f,paint)
        paint.color=Color.rgb(120,155,175); paint.textSize=10f
        c.drawText("GLISSER : ROTATION   •   VERTICAL : ZOOM",16f,height-14f,paint)
    }
}
