package fr.nuc.mir01

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.PixelFormat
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

private data class Part(val id:String, val title:String, val description:String, val physics:String)
private val parts = listOf(
    Part("plasma","Plasma D–³He","Mélange deutérium–hélium 3 ionisé au cœur de la chambre. Les collisions peuvent produire un noyau d’hélium 4 et un proton.","D + ³He → ⁴He (3,6 MeV) + p (14,7 MeV), soit 18,3 MeV par réaction. Les valeurs de température et de densité affichées sont des consignes de simulation, pas des performances démontrées."),
    Part("vessel","Chambre à vide","Enceinte étanche à très basse pression. Elle limite les interactions du plasma avec l’air et les surfaces matérielles.","Le plasma ne touche normalement pas les parois : son confinement est assuré par des champs magnétiques."),
    Part("magnets","Bobines de confinement","Bobines supraconductrices ou conductrices qui créent la géométrie du champ magnétique propre à chaque architecture.","Les contraintes réelles incluent champ critique, efforts électromagnétiques, cryogénie et stabilité MHD."),
    Part("heating","Chauffage plasma","Injection de puissance par radiofréquence, faisceaux neutres ou courant induit selon l'architecture.","Le chauffage doit compenser les pertes et amener les ions à des énergies suffisantes. Les systèmes exacts dépendent du concept."),
    Part("blanket","Blanket / couverture","Zone entourant la chambre, étudiée pour récupérer une partie de la chaleur et protéger les composants internes.","Avec D–³He, la réaction primaire est aneutronique au premier ordre, mais les réactions secondaires D–D et autres peuvent produire des neutrons."),
    Part("divertor","Divertor / extraction","Composant recevant les flux de particules et de chaleur qui quittent la région de confinement, surtout dans le tokamak.","Le divertor est soumis à des flux thermiques extrêmes. Son dessin varie fortement selon la configuration."),
    Part("primary","Circuit primaire","Boucle de refroidissement qui récupère la chaleur des composants et la transporte vers un échangeur.","Le fluide, la pression, les températures et les matériaux sont ici des hypothèses de conception à définir, pas des valeurs validées."),
    Part("pump","Pompe primaire","Assure la circulation du fluide caloporteur dans le circuit primaire.","Débit, hauteur manométrique et puissance de pompage sont des paramètres de calcul d'ingénierie."),
    Part("exchanger","Échangeur thermique","Transfère la chaleur du circuit primaire vers le circuit secondaire sans mélanger les fluides.","Le bilan thermique dépend du débit, des capacités calorifiques, des températures d'entrée et de la surface d'échange."),
    Part("secondary","Circuit secondaire","Boucle indépendante qui transporte la chaleur vers une machine de conversion thermodynamique.","Une turbine vapeur est une option de conversion, mais elle n'est pas imposée par la fusion D–³He."),
    Part("turbine","Turbine","Convertit l'énergie thermique du cycle secondaire en énergie mécanique de rotation.","Le rendement global est limité par le cycle thermodynamique et les pertes des auxiliaires."),
    Part("generator","Alternateur","Transforme l'énergie mécanique de la turbine en énergie électrique.","La puissance électrique nette doit retrancher chauffage, aimants, pompes, cryogénie et autres auxiliaires."),
    Part("direct","Conversion directe","Option de récupération électrostatique de l'énergie cinétique des particules chargées, particulièrement intéressante à étudier pour D–³He.","Concept de recherche : rendement, neutralisation, matériaux et intégration restent des défis importants."),
    Part("cooling","Rejet thermique","Condenseur et refroidissement final évacuent la chaleur non convertie en électricité.","Toute centrale doit disposer d'un puits froid et d'un bilan énergétique complet.")
)

class MainActivity : Activity() {
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private lateinit var detailTitle: TextView
    private lateinit var detailText: TextView
    private lateinit var physicsText: TextView
    private lateinit var metrics: TextView
    private var running=false
    private var targetPower=0.35f
    private var phase=0f
    private var architecture=0
    private var selected="plasma"
    private var primaryOn=true
    private var secondaryOn=true
    private var directOn=true
    private val handler=Handler(Looper.getMainLooper())
    private val archNames=listOf("TOKAMAK","STELLARATOR","FRC")
    private val archDescriptions=listOf(
        "Confinement toroïdal avec courant plasma et bobines toroïdales/poloïdales.",
        "Confinement 3D produit principalement par des bobines hélicoïdales complexes.",
        "Configuration à champ inversé, plasma compact et allongé ; conversion directe étudiée."
    )
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(7,12,19); window.navigationBarColor=Color.rgb(7,12,19)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(7,12,19)); setPadding(12,6,12,8) }
        val header=TextView(this).apply { text="N U C   /   MIR-01     •     D–³He FUSION SYSTEMS"; setTextColor(Color.rgb(104,205,231)); textSize=12f; gravity=Gravity.CENTER_VERTICAL; letterSpacing=.045f }
        root.addView(header,LinearLayout.LayoutParams(-1,38))
        status=label("SIMULATION À L’ARRÊT  •  MODÈLE CONCEPTUEL")
        root.addView(status)
        val archRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        for(i in 0..2) archRow.addView(button(archNames[i]) { architecture=i; reactor.setArchitecture(i); updateArchitecture() },LinearLayout.LayoutParams(0,44,1f))
        root.addView(archRow)
        reactor=ReactorView(this)
        root.addView(reactor,LinearLayout.LayoutParams(-1,(285*resources.displayMetrics.density).toInt()))
        val viewTools=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        viewTools.addView(button("VUE COUPE") { reactor.cutaway=!reactor.cutaway; reactor.syncScene() },LinearLayout.LayoutParams(0,40,1f))
        viewTools.addView(button("ÉCLATÉ") { reactor.exploded=!reactor.exploded; reactor.requestRender() },LinearLayout.LayoutParams(0,40,1f))
        viewTools.addView(button("REINITIALISER") { reactor.resetCamera() },LinearLayout.LayoutParams(0,40,1f))
        root.addView(viewTools)
        root.addView(label("COMPOSANTS — sélectionner pour inspecter"))
        val componentScroll=HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false }
        val componentRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        for(part in parts) componentRow.addView(button(part.title.uppercase()) { selectPart(part.id) })
        componentScroll.addView(componentRow); root.addView(componentScroll,LinearLayout.LayoutParams(-1,48))
        val detailBox=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(10,8,10,8); setBackgroundColor(Color.rgb(16,28,40)) }
        detailTitle=TextView(this).apply { textSize=14f; setTextColor(Color.rgb(105,220,239)); setTypeface(null,1) }
        detailText=TextView(this).apply { textSize=12f; setTextColor(Color.rgb(220,230,238)); setPadding(0,5,0,4) }
        physicsText=TextView(this).apply { textSize=11f; setTextColor(Color.rgb(160,190,205)) }
        detailBox.addView(detailTitle); detailBox.addView(detailText); detailBox.addView(physicsText)
        root.addView(detailBox)
        root.addView(label("CIRCUITS ET CONVERSION"))
        val circuitRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        circuitRow.addView(button("PRIMAIRE ON/OFF") { primaryOn=!primaryOn; reactor.primaryOn=primaryOn },LinearLayout.LayoutParams(0,42,1f))
        circuitRow.addView(button("SECONDAIRE ON/OFF") { secondaryOn=!secondaryOn; reactor.secondaryOn=secondaryOn },LinearLayout.LayoutParams(0,42,1f))
        circuitRow.addView(button("DIRECT ON/OFF") { directOn=!directOn; reactor.directOn=directOn },LinearLayout.LayoutParams(0,42,1f))
        root.addView(circuitRow)
        root.addView(label("PUISSANCE DE CHAUFFAGE — CONSIGNE NORMALISÉE"))
        val seek=SeekBar(this).apply { max=100; progress=35; setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s:SeekBar?,p:Int,user:Boolean) { targetPower=p/100f }
            override fun onStartTrackingTouch(s:SeekBar?) {}
            override fun onStopTrackingTouch(s:SeekBar?) {}
        }) }
        root.addView(seek)
        val actionRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        actionRow.addView(button("DÉMARRER") { running=true; status.text="DÉMARRAGE SIMULÉ"; status.setTextColor(Color.rgb(255,180,90)) },LinearLayout.LayoutParams(0,44,1f))
        actionRow.addView(button("ARRÊT") { running=false; status.text="SIMULATION À L’ARRÊT"; status.setTextColor(Color.LTGRAY) },LinearLayout.LayoutParams(0,44,1f))
        root.addView(actionRow)
        metrics=TextView(this).apply { textSize=11f; setTextColor(Color.rgb(105,210,230)); setPadding(8,8,8,8); setBackgroundColor(Color.rgb(14,24,35)) }
        root.addView(metrics)
        val caveat=TextView(this).apply { text="NOTE SCIENTIFIQUE — D–³He est une voie de fusion étudiée mais non démontrée comme source nette d'électricité. Les animations et consignes sont pédagogiques ; les circuits thermiques sont des options conceptuelles. Les réactions secondaires peuvent produire des neutrons."; setTextColor(Color.rgb(145,160,174)); textSize=10f; setPadding(2,7,2,2) }
        root.addView(caveat)
        val scroll=ScrollView(this); scroll.addView(root); setContentView(scroll)
        selectPart("plasma"); updateArchitecture(); handler.post(tick)
    }
    private fun selectPart(id:String) {
        selected=id; val p=parts.first{it.id==id}
        detailTitle.text=p.title; detailText.text=p.description; physicsText.text=p.physics
        reactor.selected=id
    }
    private fun updateArchitecture() {
        status.text=archNames[architecture]+"  •  "+archDescriptions[architecture]
        reactor.setArchitecture(architecture)
    }
    private val tick=object:Runnable {
        override fun run() {
            phase+=.035f
            val p=if(running) targetPower else 0f
            reactor.setState(p,phase)
            val temp=if(p==0f) 300f else 300f+1.1e8f*p
            metrics.text=String.format(java.util.Locale.US,
                "ARCHITECTURE : %s\nCHAUFFAGE : %.0f %%   |   TEMPÉRATURE IONIQUE MODÈLE : %.2e K\nRÉACTION : D + ³He → ⁴He + p + 18,3 MeV\nÉNERGIE : 3,6 MeV (He-4) + 14,7 MeV (proton)\nÉTAT : %s",
                archNames[architecture],p*100,temp,if(running) "ÉVOLUTION PÉDAGOGIQUE" else "AU REPOS")
            if(running) status.setTextColor(Color.rgb(80,210,160))
            handler.postDelayed(this,250)
        }
    }
    private fun label(s:String)=TextView(this).apply{text=s;setTextColor(Color.rgb(170,192,207));textSize=10f;setPadding(1,4,1,4)}
    private fun button(s:String,action:()->Unit)=Button(this).apply{text=s;textSize=9f;setTextColor(Color.WHITE);setBackgroundColor(Color.rgb(31,54,73));setPadding(5,0,5,0);setOnClickListener{action()}}
    override fun onResume(){super.onResume();if(::reactor.isInitialized)reactor.onResume()}
    override fun onPause(){if(::reactor.isInitialized)reactor.onPause();super.onPause()}
    override fun onDestroy(){handler.removeCallbacks(tick);super.onDestroy()}
}

class ReactorView(context:Context):GLSurfaceView(context) {
    private val scene=ReactorRenderer()
    private var lastX=0f; private var lastY=0f; private var lastSpan=0f
    @Volatile var cutaway=false
    @Volatile var exploded=false
    @Volatile var primaryOn=true
    @Volatile var secondaryOn=true
    @Volatile var directOn=true
    @Volatile var selected="plasma"
    init {
        // Dans un ScrollView, placer explicitement la surface OpenGL
        // dans la couche média afin qu'Android la compose au-dessus du fond.
        setZOrderMediaOverlay(true)
        // Demander un framebuffer RGBA avec tampon de profondeur.
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.RGBA_8888)
        preserveEGLContextOnPause = true
        setRenderer(scene)
        renderMode = RENDERMODE_CONTINUOUSLY
        setBackgroundColor(Color.rgb(7,12,19))
    }
    fun setState(p:Float,ph:Float){scene.power=p;scene.phase=ph}
    fun setArchitecture(a:Int){scene.architecture=a}
    fun syncScene(){scene.cutaway=cutaway;scene.exploded=exploded;scene.primaryOn=primaryOn;scene.secondaryOn=secondaryOn;scene.directOn=directOn}
    fun resetCamera(){scene.yaw=.55f;scene.pitch=.25f;scene.zoom=5.8f}
    override fun onTouchEvent(e:MotionEvent):Boolean {
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{lastX=e.x;lastY=e.y;lastSpan=0f;return true}
            MotionEvent.ACTION_POINTER_DOWN->{lastSpan=span(e);return true}
            MotionEvent.ACTION_MOVE->{
                if(e.pointerCount>=2){val s=span(e);if(lastSpan>0)scene.zoom=(scene.zoom*lastSpan/s.coerceAtLeast(1f)).coerceIn(3f,10f);lastSpan=s}
                else{scene.yaw+=(e.x-lastX)*.008f;scene.pitch=(scene.pitch+(e.y-lastY)*.008f).coerceIn(-1.3f,1.3f)}
                lastX=e.x;lastY=e.y;return true
            }
        };return true
    }
    private fun span(e:MotionEvent):Float{val x=e.getX(0)-e.getX(1);val y=e.getY(0)-e.getY(1);return sqrt(x*x+y*y)}
}

private class ReactorRenderer:GLSurfaceView.Renderer {
    @Volatile var power=0f; @Volatile var phase=0f; @Volatile var yaw=.55f; @Volatile var pitch=.25f; @Volatile var zoom=5.8f
    @Volatile var architecture=0; @Volatile var cutaway=false; @Volatile var exploded=false
    @Volatile var primaryOn=true; @Volatile var secondaryOn=true; @Volatile var directOn=true
    private var program=0; private var pos=0; private var col=0; private var mvp=0
    private val projection=FloatArray(16); private val view=FloatArray(16); private val model=FloatArray(16); private val vp=FloatArray(16); private val matrix=FloatArray(16)
    private var meshes= mutableListOf<Mesh>(); private var builtKey=""
    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?){
        GLES20.glClearColor(.025f,.045f,.068f,1f);GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glDepthFunc(GLES20.GL_LEQUAL);GLES20.glDisable(GLES20.GL_CULL_FACE);GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val vs="attribute vec3 aPos; uniform mat4 uMvp; void main(){gl_Position=uMvp*vec4(aPos,1.0);gl_PointSize=4.0;}"
        val fs="precision mediump float; uniform vec4 uColor; void main(){gl_FragColor=uColor;}"
        program=link(vs,fs);pos=GLES20.glGetAttribLocation(program,"aPos");mvp=GLES20.glGetUniformLocation(program,"uMvp");col=GLES20.glGetUniformLocation(program,"uColor")
        buildScene()
    }
    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int){GLES20.glViewport(0,0,w,h);Matrix.perspectiveM(projection,0,43f,w.toFloat()/h.coerceAtLeast(1),.1f,40f)}
    override fun onDrawFrame(gl:GL10?){
        val key="$architecture-$cutaway-$exploded-$primaryOn-$secondaryOn-$directOn"
        if(key!=builtKey)buildScene()
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setLookAtM(view,0,0f,zoom*.38f,zoom,0f,0f,0f,0f,1f,0f)
        Matrix.rotateM(view,0,pitch*57.2958f,1f,0f,0f);Matrix.rotateM(view,0,yaw*57.2958f,0f,1f,0f)
        Matrix.multiplyMM(vp,0,projection,0,view,0);GLES20.glUseProgram(program)
        for((i,mesh) in meshes.withIndex()){
            Matrix.setIdentityM(model,0)
            var color=mesh.color
            if(mesh.tag=="plasma"){
                val pulse=.86f+power*.14f+.10f*sin(phase*3f)
                Matrix.scaleM(model,0,pulse,pulse,pulse)
                color=floatArrayOf(.08f,.48f,1f,.45f+power*.45f)
            }
            if(mesh.tag=="particle"){
                color=floatArrayOf(1f,.62f,.18f,.5f+.45f*abs(sin(phase*4f+i)))
            }
            Matrix.multiplyMM(matrix,0,vp,0,model,0)
            GLES20.glUniformMatrix4fv(mvp,1,false,matrix,0);GLES20.glUniform4fv(col,1,color,0);mesh.draw(pos)
        }
    }
    private fun buildScene(){
        val m=mutableListOf<Mesh>()
        val metal=floatArrayOf(.38f,.48f,.58f,1f);val dark=floatArrayOf(.15f,.23f,.31f,1f);val blue=floatArrayOf(.12f,.48f,.72f,.9f)
        if(architecture==0){
            m.add(Mesh.torus(1.05f,.28f,64,16,0f,.26f,.34f,.43f,.65f))
            m.add(Mesh.torus(1.05f,.34f,64,10,0f,.18f,.32f,.42f,if(cutaway).18f else .9f))
            for(i in 0 until 12){val a=2*PI*i/12; m.add(Mesh.sphere(.17f,12,10,.52f,.62f,.72f,1f).translated((1.05*cos(a)).toFloat(),0f,(1.05*sin(a)).toFloat()))}
            for(i in 0 until 8){val a=2*PI*i/8;m.add(Mesh.torus(.30f,.065f,32,8,0f,.25f,.68f,.84f,1f).translated((1.05*cos(a)).toFloat(),0f,(1.05*sin(a)).toFloat()))}
        }else if(architecture==1){
            m.add(Mesh.torus(1.02f,.30f,64,16,0f,.24f,.34f,.45f,.68f))
            m.add(Mesh.torus(1.02f,.36f,64,10,0f,.16f,.29f,.38f,if(cutaway).2f else .8f))
            for(i in 0 until 8){m.add(Mesh.helix(1.18f,.42f,i*PI.toFloat()/4f,.12f,.68f,.82f,1f))}
            for(i in 0 until 10){val a=2*PI*i/10;m.add(Mesh.sphere(.11f,10,8,.48f,.58f,.68f,1f).translated((1.15*cos(a)).toFloat(),0f,(1.15*sin(a)).toFloat()))}
        }else{
            m.add(Mesh.cylinder(.72f,2.5f,48,.25f,.34f,.43f,.7f))
            m.add(Mesh.cylinder(.45f,1.8f,40,.08f,.32f,.62f,.5f,"plasma"))
            m.add(Mesh.torus(.73f,.12f,48,10,-1.2f,.25f,.67f,.83f,1f))
            m.add(Mesh.torus(.73f,.12f,48,10,1.2f,.25f,.67f,.83f,1f))
            m.add(Mesh.torus(.9f,.06f,48,8,-.75f,.42f,.55f,.68f,1f));m.add(Mesh.torus(.9f,.06f,48,8,.75f,.42f,.55f,.68f,1f))
            for(i in 0 until 8){val a=2*PI*i/8;m.add(Mesh.sphere(.12f,10,8,.4f,.65f,.82f,1f).translated((.92*cos(a)).toFloat(),0f,(.92*sin(a)).toFloat()))}
        }
        // plasma volume and animated field lines
        if(architecture!=2)m.add(Mesh.sphere(.52f,24,18,.06f,.34f,.85f,.52f,"plasma"))
        for(i in 0 until 6)m.add(Mesh.torus(1.28f,.012f,48,5,(i-2.5f)*.10f,.12f,.5f,.95f,.42f))
        for(i in 0 until 28){val a=2*PI*i/28;val x=(.5*cos(a)).toFloat();val z=(.5*sin(a)).toFloat();m.add(Mesh.line(floatArrayOf(x,-.45f,z,x*.55f,.25f,z*.55f,x,.45f,z),floatArrayOf(1f,.68f,.24f,.8f),"particle"))}
        // heat extraction: primary loop, exchanger, secondary loop, turbine and generator
        if(primaryOn){
            m.add(Mesh.pipe(listOf(floatArrayOf(-1.2f,-.7f,0f),floatArrayOf(-1.8f,-.7f,0f),floatArrayOf(-1.8f,-1.5f,0f),floatArrayOf(-.9f,-1.5f,0f)),floatArrayOf(.1f,.65f,.95f,1f)))
            m.add(Mesh.sphere(.20f,14,10,.18f,.55f,.72f,1f).translated(-1.8f,-1.1f,0f))
            m.add(Mesh.cylinder(.18f,.72f,24,.55f,.65f,.7f,1f).translated(0f,-1.5f,0f))
        }
        if(secondaryOn){
            m.add(Mesh.pipe(listOf(floatArrayOf(.2f,-1.5f,0f),floatArrayOf(.9f,-1.5f,0f),floatArrayOf(1.8f,-1.5f,0f),floatArrayOf(1.8f,-.85f,0f),floatArrayOf(2.4f,-.85f,0f)),floatArrayOf(.95f,.48f,.16f,1f)))
            m.add(Mesh.cylinder(.24f,.55f,24,.62f,.68f,.72f,1f).translated(1.8f,-.5f,0f))
            m.add(Mesh.torus(.28f,.09f,24,8,-.85f,.8f,.68f,.34f,1f).translated(1.8f,0f,0f))
            m.add(Mesh.cylinder(.18f,.5f,24,.48f,.58f,.68f,1f).translated(2.35f,-.85f,0f))
        }
        if(directOn){m.add(Mesh.pipe(listOf(floatArrayOf(0f,.35f,.85f),floatArrayOf(0f,.9f,1.15f),floatArrayOf(.6f,1.25f,1.15f)),floatArrayOf(.92f,.72f,.2f,1f)))}
        // Blanket shell and divertor / support structures
        if(!cutaway)m.add(Mesh.torus(1.42f,.13f,48,10,0f,.58f,.43f,.25f,.7f))
        m.add(Mesh.torus(.82f,.07f,48,8,-.62f,.72f,.36f,.18f,1f))
        for(i in 0 until 8){val a=2*PI*i/8;m.add(Mesh.line(floatArrayOf((1.1*cos(a)).toFloat(),-.8f,(1.1*sin(a)).toFloat(),(1.1*cos(a)).toFloat(),.8f,(1.1*sin(a)).toFloat()),metal))}
        if(exploded){
            m.add(Mesh.torus(1.65f,.12f,48,8,1.05f,.58f,.43f,.25f,.8f))
            m.add(Mesh.torus(1.65f,.12f,48,8,-1.05f,.58f,.43f,.25f,.8f))
        }
        meshes=m;builtKey="$architecture-$cutaway-$exploded-$primaryOn-$secondaryOn-$directOn"
    }
    private fun link(v:String,f:String):Int{
        fun shader(t:Int,s:String):Int{
            val id=GLES20.glCreateShader(t)
            GLES20.glShaderSource(id,s)
            GLES20.glCompileShader(id)
            val status=IntArray(1)
            GLES20.glGetShaderiv(id,GLES20.GL_COMPILE_STATUS,status,0)
            if(status[0]==0){
                val log=GLES20.glGetShaderInfoLog(id)
                android.util.Log.e("NUC-GL","Échec compilation shader: $log")
                GLES20.glDeleteShader(id)
                return 0
            }
            return id
        }
        val a=shader(GLES20.GL_VERTEX_SHADER,v)
        val b=shader(GLES20.GL_FRAGMENT_SHADER,f)
        if(a==0 || b==0) return 0
        val p=GLES20.glCreateProgram()
        GLES20.glAttachShader(p,a)
        GLES20.glAttachShader(p,b)
        GLES20.glBindAttribLocation(p,0,"aPos")
        GLES20.glLinkProgram(p)
        val status=IntArray(1)
        GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,status,0)
        if(status[0]==0){
            android.util.Log.e("NUC-GL","Échec liaison programme: "+GLES20.glGetProgramInfoLog(p))
            GLES20.glDeleteProgram(p)
            return 0
        }
        return p
    }
}

private class Mesh(private val data:FloatArray,val color:FloatArray,val tag:String="",private val mode:Int=GLES20.GL_TRIANGLES){
    private val buffer:FloatBuffer=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).apply{position(0)}
    fun draw(attribute:Int){GLES20.glEnableVertexAttribArray(attribute);GLES20.glVertexAttribPointer(attribute,3,GLES20.GL_FLOAT,false,0,buffer);GLES20.glDrawArrays(mode,0,data.size/3);GLES20.glDisableVertexAttribArray(attribute)}
    fun translated(x:Float,y:Float,z:Float):Mesh{val d=data.copyOf();for(i in d.indices step 3){d[i]+=x;d[i+1]+=y;d[i+2]+=z};return Mesh(d,color,tag,mode)}
    companion object{
        fun sphere(r:Float,st:Int,sl:Int,red:Float,g:Float,b:Float,a:Float,tag:String=""):Mesh{
            val d=ArrayList<Float>();for(y in 0 until st)for(x in 0 until sl){val p0=-PI/2+PI*y/st;val p1=-PI/2+PI*(y+1)/st;val t0=2*PI*x/sl;val t1=2*PI*(x+1)/sl
                fun v(p:Double,t:Double){d.add((r*cos(p)*cos(t)).toFloat());d.add((r*sin(p)).toFloat());d.add((r*cos(p)*sin(t)).toFloat())}
                v(p0,t0);v(p1,t0);v(p1,t1);v(p0,t0);v(p1,t1);v(p0,t1)}
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a),tag)}
        fun cylinder(r:Float,len:Float,n:Int,red:Float,g:Float,b:Float,a:Float,tag:String=""):Mesh{
            val d=ArrayList<Float>();for(i in 0 until n){val t=2*PI*i/n;val u=2*PI*(i+1)/n;val x=(r*cos(t)).toFloat();val z=(r*sin(t)).toFloat();val X=(r*cos(u)).toFloat();val Z=(r*sin(u)).toFloat()
                d.addAll(listOf(x,-len/2,z,x,len/2,z,X,len/2,Z,x,-len/2,z,X,len/2,Z,X,-len/2,Z))}
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a),tag)}
        fun torus(R:Float,r:Float,n:Int,m:Int,y:Float,red:Float,g:Float,b:Float,a:Float):Mesh{
            val d=ArrayList<Float>();for(i in 0 until n)for(j in 0 until m){fun v(u:Double,q:Double){val rr=R+r*cos(q);d.add((rr*cos(u)).toFloat());d.add((y+r*sin(q)).toFloat());d.add((rr*sin(u)).toFloat())}
                val u=2*PI*i/n;val U=2*PI*(i+1)/n;val q=2*PI*j/m;val Q=2*PI*(j+1)/m;v(u,q);v(U,q);v(U,Q);v(u,q);v(U,Q);v(u,Q)}
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,a))}
        fun line(points:FloatArray,c:FloatArray,tag:String=""):Mesh=Mesh(points,c,tag,GLES20.GL_LINE_STRIP)
        fun pipe(points:List<FloatArray>,c:FloatArray):Mesh{val d=ArrayList<Float>();for(i in 0 until points.size-1){d.addAll(points[i].toList());d.addAll(points[i+1].toList())};return Mesh(d.toFloatArray(),c,"",GLES20.GL_LINES)}
        fun helix(r:Float,y:Float,a:Float,red:Float,g:Float,b:Float,alpha:Float):Mesh{val d=ArrayList<Float>();val n=360;for(i in 0 until n){val t=2*PI*i/n*2;val u=2*PI*(i+1)/n*2;val yy=-1.05+2.1*i/n;val Y=-1.05+2.1*(i+1)/n
                d.addAll(listOf((r*cos(t+a)).toFloat(),yy.toFloat(),(r*sin(t+a)).toFloat(),(r*cos(u+a)).toFloat(),Y.toFloat(),(r*sin(u+a)).toFloat()))}
            return Mesh(d.toFloatArray(),floatArrayOf(red,g,b,alpha),"",GLES20.GL_LINES)}
    }
}
