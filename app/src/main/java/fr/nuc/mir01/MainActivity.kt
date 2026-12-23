package fr.nuc.mir01

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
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


class ReactorView(context:Context):View(context) {
    @Volatile var cutaway=false
    @Volatile var exploded=false
    @Volatile var primaryOn=true
    @Volatile var secondaryOn=true
    @Volatile var directOn=true
    @Volatile var selected="plasma"
    private var architecture=0
    private var power=0f
    private var phase=0f
    private var yaw=.35f
    private var pitch=.20f
    private var lastX=0f
    private var lastY=0f
    private val p=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style=android.graphics.Paint.Style.STROKE; strokeWidth=2f }
    private val fill=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style=android.graphics.Paint.Style.FILL }
    init { setLayerType(View.LAYER_TYPE_SOFTWARE,null); setBackgroundColor(Color.rgb(7,12,19)) }
    fun setState(v:Float,ph:Float){power=v;phase=ph;postInvalidateOnAnimation()}
    fun setArchitecture(a:Int){architecture=a;invalidate()}
    fun syncScene(){invalidate()}
    fun requestRender(){invalidate()}
    fun onResume(){}
    fun onPause(){}
    fun resetCamera(){yaw=.35f;pitch=.20f;invalidate()}
    private fun color(r:Int,g:Int,b:Int,a:Int=255)=Color.argb(a,r,g,b)
    private fun project(x:Float,y:Float,z:Float):android.graphics.PointF {
        val cy=cos(yaw);val sy=sin(yaw);val cp=cos(pitch);val sp=sin(pitch)
        val xx=x*cy-z*sy; val zz=x*sy+z*cy
        val yy=y*cp-zz*sp; val depth=y*sp+zz*cp
        val scale=width.coerceAtMost(height).toFloat()*.30f
        val perspective=4.8f/(4.8f+depth*.20f)
        return android.graphics.PointF(width*.5f+xx*scale*perspective,height*.49f-yy*scale*perspective)
    }
    private fun line(c:Canvas,a:FloatArray,b:FloatArray,col:Int,w:Float=2f){
        val q=project(a[0],a[1],a[2]);val r=project(b[0],b[1],b[2]);p.color=col;p.strokeWidth=w;p.style=android.graphics.Paint.Style.STROKE;c.drawLine(q.x,q.y,r.x,r.y,p)
    }
    private fun ring(c:Canvas,R:Float,tube:Float,y:Float,col:Int,vertical:Boolean=false,segments:Int=120){
        for(i in 0 until segments){
            val a=2*PI*i/segments;val b=2*PI*(i+1)/segments
            val x1=(R*cos(a)).toFloat();val z1=(R*sin(a)).toFloat()
            val x2=(R*cos(b)).toFloat();val z2=(R*sin(b)).toFloat()
            val yy1=if(vertical) (R*sin(a)).toFloat() else y
            val yy2=if(vertical) (R*sin(b)).toFloat() else y
            val xx1=if(vertical) 0f else x1;val zz1=if(vertical) 0f else z1
            val xx2=if(vertical) 0f else x2;val zz2=if(vertical) 0f else z2
            val q=project(xx1,yy1,zz1);val r=project(xx2,yy2,zz2)
            p.color=col;p.strokeWidth= max(1f,tube*8f);p.style=android.graphics.Paint.Style.STROKE
            c.drawLine(q.x,q.y,r.x,r.y,p)
        }
    }
    private fun pipe(c:Canvas,pts:Array<FloatArray>,col:Int){
        for(i in 0 until pts.size-1) line(c,pts[i],pts[i+1],col,5f)
    }
    override fun onDraw(c:Canvas){
        super.onDraw(c)
        c.drawColor(Color.rgb(7,12,19))
        val cyan=color(40,190,235);val blue=color(35,110,220);val metal=color(125,155,180);val pale=color(185,210,225)
        val orange=color(255,155,45);val dim=color(65,100,125,cutaway.not().let{if(it)255 else 90})
        // Ground grid / reference axes
        p.color=color(25,48,65);p.strokeWidth=1f
        for(i in -3..3){line(c,floatArrayOf(i.toFloat(),-1.6f,-2f),floatArrayOf(i.toFloat(),-1.6f,2f),p.color,1f);line(c,floatArrayOf(-3f,-1.6f,i.toFloat()),floatArrayOf(3f,-1.6f,i.toFloat()),p.color,1f)}
        if(architecture==0 || architecture==1){
            ring(c,1.05f,.28f,0f,metal)
            if(!cutaway) ring(c,1.40f,.13f,.0f,dim)
            if(architecture==0){
                for(i in 0 until 12){val a=2*PI*i/12;val x=(1.05*cos(a)).toFloat();val z=(1.05*sin(a)).toFloat()
                    ringAt(c,x,z,.23f,.16f,blue)
                }
                for(i in 0 until 8){val a=2*PI*i/8;val x=(1.05*cos(a)).toFloat();val z=(1.05*sin(a)).toFloat();line(c,floatArrayOf(x,-.75f,z),floatArrayOf(x,.75f,z),cyan,5f)}
            } else {
                for(i in 0 until 8){val phase0=i*PI/4;var prev:FloatArray?=null
                    for(j in 0..180){val t=j/180f*4f*PI;val pt=floatArrayOf((1.22*cos(t+phase0)).toFloat(),(-1.05f+j/180f*2.1f),(.42*sin(t+phase0)).toFloat());if(prev!=null)line(c,prev!!,pt,color(55,185,225),3f);prev=pt}
                }
            }
        } else {
            // FRC: elongated cylindrical vessel, end-field coils and central plasma
            cylinder(c,.72f,2.4f,metal)
            ring(c,.73f,.12f,-1.15f,cyan);ring(c,.73f,.12f,1.15f,cyan)
            ring(c,.88f,.07f,-.72f,blue);ring(c,.88f,.07f,.72f,blue)
        }
        // Glowing plasma core, represented as layered projected ellipses
        val center=project(0f,0f,0f);val rx=width*.17f;val ry=height*.105f
        fill.color=color(10,95,220,35);c.drawOval(center.x-rx,center.y-ry,center.x+rx,center.y+ry,fill)
        p.style=android.graphics.Paint.Style.STROKE;p.color=color(40,155,255,190);p.strokeWidth=3f
        c.drawOval(center.x-rx*.82f,center.y-ry*.68f,center.x+rx*.82f,center.y+ry*.68f,p)
        p.color=color(110,205,255,170);p.strokeWidth=1.5f
        c.drawOval(center.x-rx*.55f,center.y-ry*.40f,center.x+rx*.55f,center.y+ry*.40f,p)
        for(i in 0 until 18){val a=2*PI*i/18+phase;val q=project((.48*cos(a)).toFloat(),(.12*sin(a*2)).toFloat(),(.48*sin(a)).toFloat());fill.color=orange;c.drawCircle(q.x,q.y,2.5f+power*2f,fill)}
        // Heat extraction circuits and conversion train, drawn outside reactor
        if(primaryOn) pipe(c,arrayOf(floatArrayOf(-1.25f,-.65f,0f),floatArrayOf(-1.85f,-.65f,0f),floatArrayOf(-1.85f,-1.35f,0f),floatArrayOf(-.65f,-1.35f,0f)),cyan)
        if(secondaryOn) pipe(c,arrayOf(floatArrayOf(.2f,-1.35f,0f),floatArrayOf(1.0f,-1.35f,0f),floatArrayOf(1.75f,-1.35f,0f),floatArrayOf(1.75f,-.65f,0f),floatArrayOf(2.35f,-.65f,0f)),orange)
        if(primaryOn) drawUnit(c,-1.85f,-1.05f,"P",cyan)
        if(secondaryOn){drawUnit(c,1.75f,-.45f,"ÉCH",orange);drawUnit(c,2.35f,-.65f,"ALT",pale)}
        if(directOn) pipe(c,arrayOf(floatArrayOf(0f,.35f,.7f),floatArrayOf(0f,.9f,1.0f),floatArrayOf(.65f,1.15f,1.0f)),color(255,205,80))
        // Labels
        fill.color=color(130,205,225);fill.textSize=11f;fill.typeface=android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(when(architecture){0->"TOKAMAK";1->"STELLARATOR";else->"FRC"},12f,18f,fill)
        fill.textSize=9f;fill.typeface=android.graphics.Typeface.DEFAULT
        c.drawText("PLASMA D–³He",12f,height-12f,fill)
        c.drawText("Vue conceptuelle 3D • glisser pour tourner • pincer pour zoomer",12f,height-27f,fill)
    }
    private fun ringAt(c:Canvas,x:Float,z:Float,y:Float,r:Float,col:Int){
        val q=project(x,y,z);p.color=col;p.strokeWidth=5f;p.style=android.graphics.Paint.Style.STROKE;c.drawCircle(q.x,q.y,max(4f,r*width*.15f),p)
    }
    private fun cylinder(c:Canvas,r:Float,len:Float,col:Int){
        ring(c,r,.1f,-len/2,col,vertical=true);ring(c,r,.1f,len/2,col,vertical=true)
        for(i in 0 until 12){val a=2*PI*i/12;val x=(r*cos(a)).toFloat();val z=(r*sin(a)).toFloat();line(c,floatArrayOf(x,-len/2,z),floatArrayOf(x,len/2,z),col,2f)}
    }
    private fun drawUnit(c:Canvas,x:Float,y:Float,label:String,col:Int){
        val q=project(x,y,0f);p.color=col;p.strokeWidth=2f;p.style=android.graphics.Paint.Style.STROKE;c.drawRoundRect(q.x-17,q.y-13,q.x+17,q.y+13,4f,4f,p)
        fill.color=Color.WHITE;fill.textSize=9f;fill.textAlign=android.graphics.Paint.Align.CENTER;c.drawText(label,q.x,q.y+3f,fill);fill.textAlign=android.graphics.Paint.Align.LEFT
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{lastX=e.x;lastY=e.y;return true}
            MotionEvent.ACTION_MOVE->{if(e.pointerCount==1){yaw+=(e.x-lastX)*.008f;pitch=(pitch+(e.y-lastY)*.006f).coerceIn(-1f,1f);invalidate()};lastX=e.x;lastY=e.y;return true}
        };return true
    }
}
