package fr.nuc.mir01

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.opengl.GLSurfaceView
import android.opengl.GLES20
import android.opengl.Matrix
import android.content.Context
import android.widget.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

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
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(8,13,20)); setPadding(12,8,12,8) }
        val header = TextView(this).apply { text = "N U C   /   MIR-01     •     3D SYSTEM CONTROL"; setTextColor(Color.rgb(110,190,220)); textSize = 12f; gravity = Gravity.CENTER_VERTICAL; letterSpacing = .06f }
        root.addView(header, LinearLayout.LayoutParams(-1,40))
        status = label("SYSTÈME À L’ARRÊT  /  SIMULATION")
        root.addView(status)
        reactor = ReactorView(this)
        val reactorHeight = (250 * resources.displayMetrics.density).toInt()
        root.addView(reactor, LinearLayout.LayoutParams(-1, reactorHeight))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0,4,0,4) }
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
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,5,0,0) }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        power = metric("PUISSANCE", "0.0 GW"); temp = metric("TEMP. CŒUR", "25 K")
        row1.addView(power, LinearLayout.LayoutParams(0,62,1f)); row1.addView(temp, LinearLayout.LayoutParams(0,62,1f))
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        field = metric("CHAMP MAGNÉTIQUE", "0.0 T"); stability = metric("STABILITÉ PLASMA", "100 %")
        row2.addView(field, LinearLayout.LayoutParams(0,62,1f)); row2.addView(stability, LinearLayout.LayoutParams(0,62,1f))
        energy = metric("ÉNERGIE PARTICULES", "0 MeV")
        grid.addView(row1); grid.addView(row2); grid.addView(energy); root.addView(grid)
        val disclaimer = TextView(this).apply { text = "MIR-01 : modèle 3D et paramètres fictifs de démonstration, sans validité physique ou nucléaire."; setTextColor(Color.rgb(130,145,160)); textSize = 9f; setPadding(0,5,0,2) }
        root.addView(disclaimer)
        setContentView(root)
        handler.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            phase += .035
            val p = if (running) targetPower else 0.0
            reactor.setState(p, phase)
            power.text = String.format(java.util.Locale.US, "%.2f GW", p * 4.8)
            temp.text = String.format(java.util.Locale.US, "%.0f K", 25 + p * 820 + sin(phase) * p * 8)
            field.text = String.format(java.util.Locale.US, "%.1f T", .5 + p * 11.5)
            stability.text = String.format(java.util.Locale.US, "%.1f %%", (99.5 - p * 8 + sin(phase * 2) * .4).coerceIn(0.0,100.0))
            energy.text = String.format(java.util.Locale.US, "%.1f MeV", p * 14.7)
            if (running && p > 0) { status.text = if (p > .8) "PUISSANCE ÉLEVÉE  /  SURVEILLANCE" else "RÉACTEUR EN RÉGIME  /  NOMINAL"; status.setTextColor(Color.rgb(80,210,160)) }
            handler.postDelayed(this, 250)
        }
    }
    private fun label(s: String) = TextView(this).apply { text=s; setTextColor(Color.rgb(170,190,205)); textSize=10f; setPadding(0,3,0,3) }
    private fun metric(t: String,v: String) = TextView(this).apply { text="$t\n$v"; setTextColor(Color.rgb(100,210,230)); textSize=12f; setPadding(8,5,3,3); setBackgroundColor(Color.rgb(17,27,39)) }
    private fun button(t: String, action: () -> Unit) = Button(this).apply { text=t; textSize=10f; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(35,58,78)); setOnClickListener { action() } }
    override fun onResume() { super.onResume(); if (::reactor.isInitialized) reactor.onResume() }
    override fun onPause() { if (::reactor.isInitialized) reactor.onPause(); super.onPause() }
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
}

/** Real-time OpenGL ES 2.0 reactor model: orbit camera, metallic toroidal coils, frame, vessel and animated plasma. */
class ReactorView(context: Context) : GLSurfaceView(context) {
    private val scene: ReactorRenderer
    private var lastX=0f; private var lastY=0f; private var lastSpan=0f
    init {
        setEGLContextClientVersion(2)
        scene=ReactorRenderer()
        setRenderer(scene)
        renderMode=RENDERMODE_CONTINUOUSLY
        setBackgroundColor(Color.rgb(8,13,20))
    }
    fun setState(p: Double, ph: Double) { scene.power=p.toFloat(); scene.phase=ph.toFloat() }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX=e.x; lastY=e.y; lastSpan=0f; return true }
            MotionEvent.ACTION_POINTER_DOWN -> { lastSpan=span(e); return true }
            MotionEvent.ACTION_MOVE -> {
                if(e.pointerCount>=2) {
                    val s=span(e); if(lastSpan>0f) scene.zoom=(scene.zoom*lastSpan/s.coerceAtLeast(1f)).coerceIn(2.4f,7.5f); lastSpan=s
                } else {
                    scene.yaw += (e.x-lastX)*.008f
                    scene.pitch=(scene.pitch+(e.y-lastY)*.008f).coerceIn(-1.25f,1.25f)
                }
                lastX=e.x; lastY=e.y; return true
            }
        }
        return true
    }
    private fun span(e: MotionEvent): Float { val dx=e.getX(0)-e.getX(1); val dy=e.getY(0)-e.getY(1); return sqrt(dx*dx+dy*dy) }
}

private class ReactorRenderer : GLSurfaceView.Renderer {
    @Volatile var power=0f
    @Volatile var phase=0f
    @Volatile var yaw=.55f
    @Volatile var pitch=.28f
    @Volatile var zoom=4.8f
    private var program=0
    private var pos=0; private var col=0; private var mvp=0
    private var projection=FloatArray(16); private var view=FloatArray(16); private var model=FloatArray(16); private var vp=FloatArray(16); private var matrix=FloatArray(16)
    private val meshes= mutableListOf<Mesh>()
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(.025f,.045f,.068f,1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val vs="attribute vec3 aPos; uniform mat4 uMvp; void main(){ gl_Position=uMvp*vec4(aPos,1.0); gl_PointSize=3.0; }"
        val fs="precision mediump float; uniform vec4 uColor; void main(){ gl_FragColor=uColor; }"
        program=link(vs,fs); pos=GLES20.glGetAttribLocation(program,"aPos"); mvp=GLES20.glGetUniformLocation(program,"uMvp"); col=GLES20.glGetUniformLocation(program,"uColor")
        meshes.clear()
        meshes.add(Mesh.cylinder(1.05f,2.25f,64, .18f,.24f,.29f,1f))
        meshes.add(Mesh.torus(1.18f,.10f,64,12,-1.12f,.18f,.24f,.29f,1f))
        meshes.add(Mesh.torus(1.18f,.10f,64,12,1.12f,.18f,.24f,.29f,1f))
        meshes.add(Mesh.torus(.92f,.065f,64,10,-1.12f,.08f,.42f,.52f,.95f))
        meshes.add(Mesh.torus(.92f,.065f,64,10,1.12f,.08f,.42f,.52f,.95f))
        meshes.add(Mesh.sphere(.68f,32,24,.08f,.25f,.42f,.28f))
        for(i in 0 until 8) meshes.add(Mesh.coil(1.42f,2.05f, .045f, i*PI.toFloat()/4f, .58f,.64f,.70f,1f))
        for(i in 0 until 12) meshes.add(Mesh.strut(1.28f,2.35f,i*PI.toFloat()/6f,.38f,.43f,.48f,1f))
    }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { GLES20.glViewport(0,0,w,h); Matrix.perspectiveM(projection,0,42f,w.toFloat()/h.coerceAtLeast(1),.1f,30f) }
    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setLookAtM(view,0,0f,0f,zoom,0f,0f,0f,0f,1f,0f)
        Matrix.rotateM(view,0,pitch*57.2958f,1f,0f,0f); Matrix.rotateM(view,0,yaw*57.2958f,0f,1f,0f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        GLES20.glUseProgram(program)
        for((i,mesh) in meshes.withIndex()) {
            Matrix.setIdentityM(model,0)
            var color=mesh.color
            if(i==5) { val pulse=.78f+power*.22f+.12f*sin(phase*3f); Matrix.scaleM(model,0,pulse,pulse,pulse); color=floatArrayOf(.06f,.42f,1f,.42f+power*.42f) }
            Matrix.multiplyMM(matrix,0,vp,0,model,0)
            GLES20.glUniformMatrix4fv(mvp,1,false,matrix,0); GLES20.glUniform4fv(col,1,color,0)
            mesh.draw(pos)
        }
        // animated magnetic field rings around the plasma chamber
        val field=Mesh.torus(1.0f,.012f,80,6,1.12f+.035f*sin(phase),.08f,.48f,.9f,.38f)
        Matrix.setIdentityM(model,0); Matrix.multiplyMM(matrix,0,vp,0,model,0)
        GLES20.glUniformMatrix4fv(mvp,1,false,matrix,0); GLES20.glUniform4fv(col,1,field.color,0); field.draw(pos)
    }
    private fun link(v:String,f:String):Int {
        fun shader(type:Int,src:String):Int { val s=GLES20.glCreateShader(type); GLES20.glShaderSource(s,src); GLES20.glCompileShader(s); return s }
        val a=shader(GLES20.GL_VERTEX_SHADER,v); val b=shader(GLES20.GL_FRAGMENT_SHADER,f); val p=GLES20.glCreateProgram()
        GLES20.glAttachShader(p,a); GLES20.glAttachShader(p,b); GLES20.glLinkProgram(p); return p
    }
}

private class Mesh(private val data:FloatArray,val color:FloatArray,private val mode:Int=GLES20.GL_TRIANGLES) {
    private val buffer:FloatBuffer=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).apply{position(0)}
    fun draw(attribute:Int) { GLES20.glEnableVertexAttribArray(attribute); GLES20.glVertexAttribPointer(attribute,3,GLES20.GL_FLOAT,false,0,buffer); GLES20.glDrawArrays(mode,0,data.size/3); GLES20.glDisableVertexAttribArray(attribute) }
    companion object {
        fun sphere(r:Float,stacks:Int,slices:Int,red:Float,g:Float,b:Float,a:Float):Mesh {
            val d=ArrayList<Float>()
            for(y in 0 until stacks) for(x in 0 until slices) {
                val p0=-PI/2+PI*y/stacks; val p1=-PI/2+PI*(y+1)/stacks; val t0=2*PI*x/slices; val t1=2*PI*(x+1)/slices
                fun v(p:Double,t:Double){d.add((r*cos(p)*cos(t)).toFloat());d.add((r*sin(p)).toFloat());d.add((r*cos(p)*sin(t)).toFloat())}
                v(p0,t0);v(p1,t0);v(p1,t1);v(p0,t0);v(p1,t1);v(p0,t1)
            }
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a))
        }
        fun cylinder(r:Float,len:Float,n:Int,red:Float,g:Float,b:Float,a:Float):Mesh {
            val d=ArrayList<Float>()
            for(i in 0 until n){ val t=2*PI*i/n; val u=2*PI*(i+1)/n; val x=(r*cos(t)).toFloat();val z=(r*sin(t)).toFloat();val X=(r*cos(u)).toFloat();val Z=(r*sin(u)).toFloat()
                d.addAll(listOf(x,-len/2,z,x,len/2,z,X,len/2,Z,x,-len/2,z,X,len/2,Z,X,-len/2,Z)) }
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a))
        }
        fun torus(R:Float,r:Float,n:Int,m:Int,y:Float,red:Float,g:Float,b:Float,a:Float):Mesh {
            val d=ArrayList<Float>()
            for(i in 0 until n) for(j in 0 until m) {
                fun vertex(u:Double,ang:Double){val rr=R+r*cos(ang);d.add((rr*cos(u)).toFloat());d.add((y+r*sin(ang)).toFloat());d.add((rr*sin(u)).toFloat())}
                val u=2*PI*i/n;val U=2*PI*(i+1)/n;val vv=2*PI*j/m;val V=2*PI*(j+1)/m
                vertex(u,vv);vertex(U,vv);vertex(U,V);vertex(u,vv);vertex(U,V);vertex(u,V)
            }
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a))
        }
        fun coil(R:Float,len:Float,r:Float,angle:Float,red:Float,g:Float,b:Float,a:Float):Mesh {
            val d=ArrayList<Float>(); val steps=180
            for(i in 0 until steps){val t=2*PI*i/steps*5; val u=2*PI*(i+1)/steps*5
                val x=R*cos(t);val z=R*sin(t);val X=R*cos(u);val Z=R*sin(u)
                d.addAll(listOf((x*cos(angle)).toFloat(),(-len/2+len*i/steps).toFloat(),(z*cos(angle)).toFloat(),(X*cos(angle)).toFloat(),(-len/2+len*(i+1)/steps).toFloat(),(Z*cos(angle)).toFloat(),(x*cos(angle)+r).toFloat(),(-len/2+len*i/steps).toFloat(),(z*cos(angle)).toFloat()))
            }
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a),GLES20.GL_LINES)
        }
        fun strut(R:Float,len:Float,angle:Float,red:Float,g:Float,b:Float,a:Float):Mesh {
            val x=R*cos(angle);val z=R*sin(angle)
            return Mesh(floatArrayOf(x.toFloat(),-len/2,z.toFloat(),x.toFloat(),len/2,z.toFloat()),floatArrayOf(red,g,b,a),GLES20.GL_LINES)
        }
    }
}
