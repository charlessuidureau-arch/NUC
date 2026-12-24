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
import android.content.Context
import android.widget.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Part(val id:String, val title:String, val description:String, val physics:String)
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
    private lateinit var metrics: TextView
    private var running=false
    private var targetPower=0.35f
    private var phase=0f
    private var architecture=0
    private var selected="plasma"
    private lateinit var mainRoot:LinearLayout
    private lateinit var mainScroll:ScrollView
    private var fullscreen=false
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
        mainRoot=root
        val header=TextView(this).apply { text="N U C   /   MIR-01     •     D–³He FUSION SYSTEMS"; setTextColor(Color.rgb(104,205,231)); textSize=12f; gravity=Gravity.CENTER_VERTICAL; letterSpacing=.045f }
        root.addView(header,LinearLayout.LayoutParams(-1,38))
        status=label("SIMULATION À L’ARRÊT  •  MODÈLE CONCEPTUEL")
        root.addView(status)
        val archRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        for(i in 0..2) archRow.addView(button(archNames[i]) { architecture=i; reactor.setArchitecture(i); updateArchitecture() },LinearLayout.LayoutParams(0,44,1f))
        root.addView(archRow)
        reactor=ReactorView(this).apply { onPartSelected={ id -> selectPart(id,false) } }
        root.addView(reactor,LinearLayout.LayoutParams(-1,(390*resources.displayMetrics.density).toInt()))
        val viewTools=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        viewTools.addView(button("VUE COUPE") { reactor.cutaway=!reactor.cutaway; reactor.syncScene() },LinearLayout.LayoutParams(0,40,1f))
        viewTools.addView(button("ÉCLATÉ") { reactor.exploded=!reactor.exploded; reactor.requestRender() },LinearLayout.LayoutParams(0,40,1f))
        viewTools.addView(button("REINITIALISER") { reactor.resetCamera() },LinearLayout.LayoutParams(0,40,1f))
        viewTools.addView(button("PLEIN ÉCRAN") { toggleFullscreen() },LinearLayout.LayoutParams(0,40,1f))
        root.addView(viewTools)
        root.addView(label("COMPOSANTS — sélectionner pour inspecter"))
        val componentScroll=HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false }
        val componentRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        for(part in parts) componentRow.addView(button(part.title.uppercase()) { selectPart(part.id,true) })
        componentScroll.addView(componentRow); root.addView(componentScroll,LinearLayout.LayoutParams(-1,48))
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
        val scroll=ScrollView(this).apply { isFillViewport=true }; mainScroll=scroll; scroll.addView(root); setContentView(scroll)
        selectPart("plasma"); updateArchitecture(); handler.post(tick)
    }
    private fun toggleFullscreen() {
        fullscreen=!fullscreen
        for(i in 0 until mainRoot.childCount){
            val child=mainRoot.getChildAt(i)
            if(child!==reactor)child.visibility=if(fullscreen) View.GONE else View.VISIBLE
        }
        mainRoot.setPadding(if(fullscreen)0 else 12,if(fullscreen)0 else 6,if(fullscreen)0 else 12,if(fullscreen)0 else 8)
        val lp=reactor.layoutParams
        lp.height=if(fullscreen) resources.displayMetrics.heightPixels else (390*resources.displayMetrics.density).toInt()
        reactor.layoutParams=lp
        mainScroll.isVerticalScrollBarEnabled=!fullscreen
        window.decorView.systemUiVisibility=if(fullscreen) (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) else View.SYSTEM_UI_FLAG_VISIBLE
        reactor.invalidate()
    }
    override fun onBackPressed(){if(fullscreen)toggleFullscreen() else super.onBackPressed()}
    private fun selectPart(id:String, showLarge:Boolean=false) {
        selected=id
        val p=parts.first{it.id==id}
        reactor.setSelectedPart(p)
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
            handler.postDelayed(this,33)
        }
    }
    private fun label(s:String)=TextView(this).apply{text=s;setTextColor(Color.rgb(170,192,207));textSize=10f;setPadding(1,4,1,4)}
    private fun button(s:String,action:()->Unit)=Button(this).apply{text=s;textSize=9f;setTextColor(Color.WHITE);setBackgroundColor(Color.rgb(31,54,73));setPadding(5,0,5,0);setOnClickListener{action()}}
    override fun onResume(){super.onResume();if(::reactor.isInitialized)reactor.onResume()}
    override fun onPause(){if(::reactor.isInitialized)reactor.onPause();super.onPause()}
    override fun onDestroy(){handler.removeCallbacks(tick);super.onDestroy()}
}


private data class P3(val x:Float,val y:Float,val z:Float)
private data class Face3(val points:List<P3>,val color:Int,val kind:String)

class ReactorView(context:Context):View(context) {
    @Volatile var cutaway=false
    @Volatile var exploded=false
    @Volatile var primaryOn=true
    @Volatile var secondaryOn=true
    @Volatile var directOn=true
    @Volatile var selected="plasma"
    private var selectedTitle="Plasma D–³He"
    private var selectedDescription="Mélange deutérium–hélium 3 ionisé au cœur de la chambre."
    private var architecture=0
    private var power=0f
    private var phase=0f
    private var yaw=.55f
    private var pitch=.28f
    private var zoom=1f
    private var oldX=0f
    private var oldY=0f
    private var downX=0f
    private var downY=0f
    private var pinch=0f
    private var touchMoved=false
    private var velocityX=0f
    private var velocityY=0f
    private var lastMoveTime=0L
    private val inertia=object:Runnable {
        override fun run() {
            if(abs(velocityX)+abs(velocityY)<0.0008f)return
            yaw+=velocityX
            pitch=(pitch+velocityY).coerceIn(-1.1f,1.1f)
            velocityX*=.91f
            velocityY*=.91f
            postInvalidateOnAnimation()
            postDelayed(this,16)
        }
    }
    var onPartSelected:((String)->Unit)?=null
    private val faces=ArrayList<Face3>()
    private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val textPaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=Color.CYAN;textSize=11f}
    init { setLayerType(View.LAYER_TYPE_SOFTWARE,null);setBackgroundColor(Color.rgb(7,12,19));buildModel() }
    fun setState(v:Float,ph:Float){power=v;phase=ph;postInvalidateOnAnimation()}
    fun setSelectedPart(p:Part){selected=p.id;selectedTitle=p.title;selectedDescription=p.description;postInvalidateOnAnimation()}
    fun setArchitecture(a:Int){architecture=a;buildModel();invalidate()}
    fun syncScene(){buildModel();invalidate()}
    fun requestRender(){buildModel();invalidate()}
    fun onResume(){}
    fun onPause(){}
    fun resetCamera(){yaw=.55f;pitch=.28f;zoom=1f;invalidate()}
    private fun face(a:P3,b:P3,c:P3,d:P3,col:Int,k:String){faces.add(Face3(listOf(a,b,c,d),col,k))}
    private fun torus(R:Float,r:Float,y:Float,col:Int,k:String,major:Int=64,minor:Int=12,cut:Boolean=false,offset:Float=0f){
        for(i in 0 until major){val t=2*PI*i/major;val tn=2*PI*(i+1)/major
            if(cut && sin((t+tn)*.5)<0)continue
            for(j in 0 until minor){val u=2*PI*j/minor;val un=2*PI*(j+1)/minor
                fun v(a:Double,b:Double):P3 {val rr=R+offset+r*cos(b);return P3((rr*cos(a)).toFloat(),(y+r*sin(b)).toFloat(),(rr*sin(a)).toFloat())}
                face(v(t,u),v(tn,u),v(tn,un),v(t,un),col,k)
            }
        }
    }
    private fun tube(path:List<P3>,r:Float,col:Int,k:String,sides:Int=8){
        for(i in 0 until path.size-1){val a=path[i];val b=path[i+1];val dx=b.x-a.x;val dy=b.y-a.y;val dz=b.z-a.z
            val l=sqrt(dx*dx+dy*dy+dz*dz).coerceAtLeast(.0001f)
            val ux=-dy/l;val uy=dx/l;val uz=0f
            val vx=dy*uz-dz*uy;val vy=dz*ux-dx*uz;val vz=dx*uy-dy*ux
            for(s in 0 until sides){val q=2*PI*s/sides;val qn=2*PI*(s+1)/sides
                fun ring(p:P3,t:Double)=P3(p.x+r*(ux*cos(t)+vx*sin(t)).toFloat(),p.y+r*(uy*cos(t)+vy*sin(t)).toFloat(),p.z+r*(uz*cos(t)+vz*sin(t)).toFloat())
                face(ring(a,q),ring(b,q),ring(b,qn),ring(a,qn),col,k)
            }
        }
    }
    private fun cylinder(r:Float,len:Float,col:Int,k:String,cy:Float=0f,n:Int=48){
        for(i in 0 until n){val a=2*PI*i/n;val b=2*PI*(i+1)/n
            face(P3((r*cos(a)).toFloat(),cy-len/2,(r*sin(a)).toFloat()),P3((r*cos(b)).toFloat(),cy-len/2,(r*sin(b)).toFloat()),P3((r*cos(b)).toFloat(),cy+len/2,(r*sin(b)).toFloat()),P3((r*cos(a)).toFloat(),cy+len/2,(r*sin(a)).toFloat()),col,k)
        }
    }
    private fun cube(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,col:Int,k:String){
        val x0=x-sx/2;val x1=x+sx/2;val y0=y-sy/2;val y1=y+sy/2;val z0=z-sz/2;val z1=z+sz/2
        val a=P3(x0,y0,z0);val b=P3(x1,y0,z0);val c=P3(x1,y1,z0);val d=P3(x0,y1,z0);val e=P3(x0,y0,z1);val f=P3(x1,y0,z1);val g=P3(x1,y1,z1);val h=P3(x0,y1,z1)
        face(a,b,c,d,col,k);face(e,h,g,f,col,k);face(a,e,f,b,col,k);face(d,c,g,h,col,k);face(a,d,h,e,col,k);face(b,f,g,c,col,k)
    }
    private fun buildModel(){
        faces.clear()
        val steel=Color.rgb(145,163,178);val silver=Color.rgb(195,207,218);val dark=Color.rgb(65,83,103)
        val blue=Color.rgb(35,105,235);val copper=Color.rgb(190,105,55);val cyan=Color.rgb(35,185,225);val gold=Color.rgb(225,178,42)
        if(architecture<2){
            // Closed toroidal vacuum vessel with inner liner.
            torus(1.02f,.30f,0f,steel,"vessel",72,16,cutaway)
            torus(1.02f,.075f,0f,silver,"liner",72,10,cutaway,.24f)
            if(architecture==0){
                // Twelve individually meshed toroidal-field coils.
                for(i in 0 until 12){val t=2*PI*i/12
                    val path=(0..72).map{j->val u=2*PI*j/72;val rr=1.04+.48*cos(u);P3((rr*cos(t)).toFloat(),(.48*sin(u)).toFloat(),(rr*sin(t)).toFloat())}
                    tube(path,.075f,blue,"magnets",10)
                }
                for(y in listOf(-.62f,-.34f,.34f,.62f))torus(1.43f,.075f,y,copper,"poloidal",64,10,cutaway)
                cylinder(.23f,1.35f,dark,"solenoid")
                for(y in listOf(-.83f,.83f))cylinder(.34f,.22f,gold,"injector",y)
            }else{
                // Non-planar modular helical coils wrapped around the torus.
                for(k0 in 0 until 5){val ph=k0*2*PI/5
                    val path=(0..480).map{j->val t=4*PI*j/480;val u=3*t+ph;val rr=1.30+.24*cos(u);P3((rr*cos(t)).toFloat(),(.24*sin(u)).toFloat(),(rr*sin(t)).toFloat())}
                    tube(path,.09f,blue,"magnets",10)
                }
                for(y in listOf(-.78f,.78f))torus(1.06f,.085f,y,copper,"trim",64,10,cutaway)
                for(i in 0..3)cube(-1.4f+i*.92f,-.92f,0f,.34f,.32f,.42f,gold,"heating")
            }
            for(i in 0 until 8){val t=2*PI*i/8;val x=(1.34*cos(t)).toFloat();val z=(1.34*sin(t)).toFloat()
                cube(x,-.78f,z,.30f,.20f,.30f,dark,"divertor");cube(x,-1.02f,z,.38f,.12f,.38f,silver,"support")
            }
            for(i in 0 until 6){val t=2*PI*i/6;val x=(1.1*cos(t)).toFloat();val z=(1.1*sin(t)).toFloat()
                tube(listOf(P3(x,.2f,z),P3(x*1.35f,.42f,z*1.35f),P3(x*1.5f,.68f,z*1.5f)),.08f,silver,"ports",10)
            }
        }else{
            // FRC cylindrical chamber, end-field coils and axial injectors.
            cylinder(.84f,2.75f,steel,"vessel",0f,64);cylinder(.68f,2.5f,dark,"liner",0f,64)
            for(y in listOf(-1.08f,-.82f,.82f,1.08f))torus(.84f,.13f,y,blue,"formation",56,12)
            for(y in listOf(-1.28f,1.28f)){cylinder(.48f,.20f,gold,"injector",y,40)
                for(i in 0 until 8){val t=2*PI*i/8;tube(listOf(P3((.84*cos(t)).toFloat(),y,(.84*sin(t)).toFloat()),P3((1.08*cos(t)).toFloat(),y*1.1f,(1.08*sin(t)).toFloat())),.05f,silver,"end-support")}
            }
            for(y in listOf(-.56f,.56f))torus(.84f,.09f,y,copper,"trim",56,10)
            cylinder(.48f,1.65f,Color.rgb(20,85,205),"plasma")
            torus(.4f,.13f,-.78f,cyan,"plasma-end");torus(.4f,.13f,.78f,cyan,"plasma-end")
        }
        // Mechanical detail pass: port flanges, bolt heads, coil support rails and diagnostics.
        if(architecture<2){
            for(i in 0 until 6){
                val t=2*PI*i/6
                val x=(1.1*cos(t)).toFloat();val z=(1.1*sin(t)).toFloat()
                // Flanged vacuum port collars and radial bolt pattern.
                tube(listOf(P3(x*1.35f,.42f,z*1.35f),P3(x*1.43f,.48f,z*1.43f)),.135f,gold,"flange",12)
                for(b in 0 until 8){
                    val q=2*PI*b/8
                    cube(x*1.47f+(.10*cos(q)).toFloat(),.48f+(.10*sin(q)).toFloat(),z*1.47f,.045f,.045f,.045f,dark,"bolts")
                }
            }
            // Segmented structural cradle under the torus.
            for(i in 0 until 12){
                val t=2*PI*i/12;val x=(1.25*cos(t)).toFloat();val z=(1.25*sin(t)).toFloat()
                cube(x,-1.18f,z,.22f,.34f,.22f,dark,"cradle")
                cube(x,-1.37f,z,.38f,.10f,.32f,silver,"baseplate")
            }
            // Cooling manifolds and service rails around magnet assemblies.
            for(y in listOf(-.52f,.52f)){
                torus(1.62f,.035f,y,cyan,"coil-cooling",72,8,cutaway)
            }
        }else{
            // FRC end flanges, tie rods and service ports.
            for(y in listOf(-1.39f,1.39f)){
                torus(.84f,.12f,y,silver,"end-flange",56,10)
                for(b in 0 until 12){
                    val t=2*PI*b/12
                    cube((.84*cos(t)).toFloat(),y,(.84*sin(t)).toFloat(),.075f,.10f,.075f,gold,"bolts")
                }
            }
            for(i in 0 until 8){
                val t=2*PI*i/8;val x=(.95*cos(t)).toFloat();val z=(.95*sin(t)).toFloat()
                tube(listOf(P3(x,-1.15f,z),P3(x*1.18f,0f,z*1.18f),P3(x,1.15f,z)),.045f,dark,"tie-rods")
            }
        }
        // Shared conceptual thermal conversion skid and independent pipe loops.
        if(primaryOn){tube(listOf(P3(-1.25f,-.65f,0f),P3(-1.8f,-.65f,0f),P3(-1.8f,-1.15f,0f),P3(-.85f,-1.15f,0f)),.065f,cyan,"primary")
            // Centrifugal pump casing, motor, coupling and exchanger shell with tube bundle.
            cube(-1.8f,-1.35f,0f,.42f,.32f,.42f,dark,"pump")
            cylinder(.19f,.46f,blue,"pump-motor",-1.62f,32)
            tube(listOf(P3(-1.8f,-1.35f,0f),P3(-1.52f,-1.35f,0f)),.07f,gold,"coupling")
            cube(-.55f,-1.25f,0f,.62f,.72f,.68f,silver,"exchanger")
            for(i in 0..5)cube(-.78f+i*.09f,-1.25f,.36f,.035f,.58f,.08f,cyan,"exchanger-fins")
            for(i in 0..3)tube(listOf(P3(-.78f,-1.48f+i*.14f,-.37f),P3(-.32f,-1.48f+i*.14f,-.37f)),.025f,gold,"tube-bundle")
            tube(listOf(P3(-1.8f,-1.12f,0f),P3(-1.8f,-.98f,0f)),.08f,cyan,"valve")
            cube(-1.8f,-.94f,0f,.20f,.06f,.20f,gold,"valve-handle")}
        if(secondaryOn){tube(listOf(P3(-.25f,-1.25f,0f),P3(.45f,-1.25f,0f),P3(1.05f,-1.25f,0f),P3(1.55f,-.75f,0f)),.065f,Color.rgb(255,140,35),"secondary")
            cube(1.15f,-1.48f,0f,.55f,.35f,.55f,dark,"turbine")
            for(i in 0..5)cube(1.15f,-1.25f+i*.07f,0f,.48f,.025f,.48f,silver,"turbine-casing")
            cylinder(.24f,.45f,gold,"generator",-1.5f,32)
            tube(listOf(P3(1.15f,-1.48f,0f),P3(1.15f,-1.72f,0f),P3(.85f,-1.72f,0f)),.055f,gold,"generator-shaft")
            cube(.72f,-1.72f,0f,.32f,.24f,.32f,blue,"alternator")}
        if(directOn)for(i in -1..1)tube(listOf(P3(i*.22f,.3f,.72f),P3(i*.34f,.75f,1.05f),P3(i*.48f,1.12f,1.2f)),.045f,gold,"direct")
        for(i in -1..1)cube(i*.48f,1.02f,-1.35f,.26f,.34f,.30f,silver,"diagnostics")
        if(exploded){
            val moved=faces.map{f->val dy=when(f.kind){"magnets","poloidal","trim","formation"->if(f.points.map{it.y}.average()>0).35f else -.35f;"ports","injector"->.25f;else->0f}
                Face3(f.points.map{P3(it.x,it.y+dy,it.z)},f.color,f.kind)}
            faces.clear();faces.addAll(moved)
        }
    }
    private data class Q(val x:Float,val y:Float,val z:Float)
    private fun project(v:P3):Q{
        val cy=cos(yaw);val sy=sin(yaw);val cp=cos(pitch);val sp=sin(pitch)
        val x=v.x*cy-v.z*sy;val z=v.x*sy+v.z*cy;val y=v.y*cp-z*sp;val depth=v.y*sp+z*cp
        val s=min(width,height)*.34f*zoom;val perspective=4.8f/(4.8f+depth*.16f)
        return Q(width*.5f+x*s*perspective,height*.52f-y*s*perspective,depth)
    }
    private fun lit(col:Int,f:Face3):Int{
        val a=f.points[0];val b=f.points[1];val c=f.points[2]
        val ux=b.x-a.x;val uy=b.y-a.y;val uz=b.z-a.z;val vx=c.x-a.x;val vy=c.y-a.y;val vz=c.z-a.z
        val nx=uy*vz-uz*vy;val ny=uz*vx-ux*vz;val nz=ux*vy-uy*vx;val n=sqrt(nx*nx+ny*ny+nz*nz).coerceAtLeast(.0001f)
        val l=(.38f+.62f*abs((nx*.35f+ny*.78f+nz*.5f)/n)).coerceIn(.22f,1f)
        return Color.rgb((Color.red(col)*l).toInt(),(Color.green(col)*l).toInt(),(Color.blue(col)*l).toInt())
    }
    private fun partForKind(kind:String):String = when(kind) {
        "plasma","plasma-end" -> "plasma"
        "magnets","poloidal","trim","formation","coil-cooling","solenoid" -> "magnets"
        "pump","pump-motor","coupling" -> "pump"
        "exchanger","exchanger-fins","tube-bundle" -> "exchanger"
        "secondary" -> "secondary"
        "turbine","turbine-casing" -> "turbine"
        "generator","alternator","generator-shaft" -> "generator"
        "direct" -> "direct"
        "primary","valve","valve-handle" -> "primary"
        "heating","injector" -> "heating"
        "divertor" -> "divertor"
        "blanket","liner","vessel","ports","flange","bolts","support","cradle","baseplate","diagnostics","end-flange","tie-rods" -> "vessel"
        else -> "vessel"
    }
    private fun gray(col:Int):Int {
        val y=(.2126*Color.red(col)+.7152*Color.green(col)+.0722*Color.blue(col)).toInt().coerceIn(0,255)
        return Color.rgb((y*.78f).toInt(),(y*.78f).toInt(),(y*.82f).toInt())
    }
    private fun vivid(col:Int):Int {
        val r=(Color.red(col)*1.12f+28f).toInt().coerceIn(0,255)
        val g=(Color.green(col)*1.12f+105f).toInt().coerceIn(0,255)
        val b=(Color.blue(col)*1.10f+125f).toInt().coerceIn(0,255)
        return Color.rgb(r,g,b)
    }
    private fun drawSelectionOverlay(c:Canvas, anchorX:Float, anchorY:Float, hasAnchor:Boolean) {
        val density=resources.displayMetrics.density
        val margin=12f*density
        val boxH=94f*density
        val boxTop=height-boxH-margin
        val boxLeft=margin
        val boxRight=width-margin
        val accent=Color.rgb(48,218,255)
        val anchorEndX=(boxRight-34f*density).coerceIn(boxLeft+24f*density,boxRight-18f*density)
        if(hasAnchor) {
            paint.style=android.graphics.Paint.Style.STROKE
            paint.strokeCap=android.graphics.Paint.Cap.ROUND
            paint.strokeWidth=5f*density
            paint.color=Color.argb(75,48,218,255)
            val glow=android.graphics.Path().apply{moveTo(anchorX,anchorY);lineTo(anchorEndX,boxTop)}
            c.drawPath(glow,paint)
            paint.strokeWidth=1.8f*density
            paint.color=accent
            c.drawPath(glow,paint)
            paint.style=android.graphics.Paint.Style.FILL
            c.drawCircle(anchorX,anchorY,4f*density,paint)
        }
        paint.style=android.graphics.Paint.Style.FILL
        paint.color=Color.argb(242,10,25,37)
        val rect=android.graphics.RectF(boxLeft,boxTop,boxRight,boxTop+boxH)
        c.drawRoundRect(rect,12f*density,12f*density,paint)
        paint.style=android.graphics.Paint.Style.STROKE
        paint.strokeWidth=1.4f*density
        paint.color=accent
        c.drawRoundRect(rect,12f*density,12f*density,paint)
        paint.style=android.graphics.Paint.Style.FILL
        paint.color=accent
        paint.textSize=13f*density
        paint.typeface=android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(selectedTitle.uppercase(),boxLeft+13f*density,boxTop+23f*density,paint)
        paint.color=Color.rgb(220,232,240)
        paint.textSize=11f*density
        paint.typeface=android.graphics.Typeface.DEFAULT
        val maxWidth=boxRight-boxLeft-26f*density
        val words=selectedDescription.replace("\\n"," ")
        var line=StringBuilder()
        var y=boxTop+44f*density
        var lines=0
        for(word in words.split(" ")) {
            val candidate=if(line.isEmpty()) word else line.toString()+" "+word
            if(paint.measureText(candidate)>maxWidth && line.isNotEmpty()) {
                c.drawText(line.toString(),boxLeft+13f*density,y,paint)
                y+=15f*density;lines++
                line=StringBuilder(word)
                if(lines>=2)break
            } else { if(line.isNotEmpty())line.append(" ");line.append(word) }
        }
        if(lines<2 && line.isNotEmpty()) c.drawText(line.toString(),boxLeft+13f*density,y,paint)
    }
    override fun onDraw(c:Canvas){
        super.onDraw(c);c.drawColor(Color.rgb(7,12,19))
        val ordered=faces.map{f->f to f.points.map{project(it)}}.sortedByDescending{it.second.map{p->p.z}.average()}
        var selectedX=0f
        var selectedY=0f
        var selectedCount=0
        for((f,pts) in ordered){
            if(cutaway&&(f.kind=="vessel"||f.kind=="liner")&&pts.map{it.x}.average()<width*.5f)continue
            val path=android.graphics.Path();path.moveTo(pts[0].x,pts[0].y);for(i in 1 until pts.size)path.lineTo(pts[i].x,pts[i].y);path.close()
            val isSelected=partForKind(f.kind)==selected
            val cx=pts.map{it.x}.average().toFloat()
            val cy=pts.map{it.y}.average().toFloat()
            if(isSelected){selectedX+=cx;selectedY+=cy;selectedCount++}
            paint.style=android.graphics.Paint.Style.FILL
            paint.color=if(isSelected)vivid(lit(f.color,f)) else gray(lit(f.color,f))
            c.drawPath(path,paint)
            paint.style=android.graphics.Paint.Style.STROKE
            if(isSelected){paint.strokeWidth=1.35f;paint.color=Color.argb(210,55,225,255)}
            else {paint.strokeWidth=.5f;paint.color=Color.argb(42,220,230,238)}
            c.drawPath(path,paint)
        }
        paint.style=android.graphics.Paint.Style.FILL
        fun flow(points:List<P3>,color:Int,enabled:Boolean,widthPx:Float){
            if(!enabled)return
            val path=android.graphics.Path()
            points.forEachIndexed{idx,p->val q=project(p);if(idx==0)path.moveTo(q.x,q.y) else path.lineTo(q.x,q.y)}
            paint.style=android.graphics.Paint.Style.STROKE
            paint.strokeCap=android.graphics.Paint.Cap.ROUND
            paint.strokeWidth=widthPx*3f
            paint.color=Color.argb(55,Color.red(color),Color.green(color),Color.blue(color))
            c.drawPath(path,paint)
            paint.strokeWidth=widthPx
            paint.color=color
            c.drawPath(path,paint)
            paint.strokeWidth=2f
            paint.color=Color.WHITE
            paint.pathEffect=android.graphics.DashPathEffect(floatArrayOf(9f,13f),-phase*34f)
            c.drawPath(path,paint)
            paint.pathEffect=null
            paint.style=android.graphics.Paint.Style.FILL
        }
        flow(listOf(P3(-1.25f,-.65f,0f),P3(-1.8f,-.65f,0f),P3(-1.8f,-1.15f,0f),P3(-.85f,-1.15f,0f)),Color.CYAN,primaryOn,7f)
        flow(listOf(P3(-.25f,-1.25f,0f),P3(.45f,-1.25f,0f),P3(1.05f,-1.25f,0f),P3(1.55f,-.75f,0f)),Color.rgb(255,145,45),secondaryOn,7f)
        if(directOn)flow(listOf(P3(-.25f,.3f,.72f),P3(0f,.72f,1.05f),P3(.25f,1.12f,1.2f)),Color.YELLOW,true,4f)

        // Animated illustrative plasma filaments, clipped to the open chamber view.
        if(cutaway || architecture==2){
            val pink=Color.rgb(255,45,158)
            val dim=selected!="plasma" && selected!="vessel"
            fun plasmaPoint(t:Double, strand:Int):P3 {
                val wobble=.035*sin(9*t+phase*2+strand*.8)
                return if(architecture==2) P3((.30*cos(t*2+strand)+wobble).toFloat(),(-.78+1.56*t/(2*PI)).toFloat(),(.30*sin(t*2+strand)).toFloat())
                else {val r=1.02+.10*cos(strand*1.7+t*3+phase)+wobble
                    P3((r*cos(t)).toFloat(),(.12*sin(t*4+strand+phase*2)).toFloat(),(r*sin(t)).toFloat())}
            }
            for (strand in 0..5){
                val path=android.graphics.Path()
                val start=if(architecture==2) 0.0 else 0.0
                val end=if(architecture==2) 2*PI else if(cutaway) PI else 2*PI
                for(i in 0..90){val t=start+(end-start)*i/90;val q=project(plasmaPoint(t,strand))
                    if(i==0)path.moveTo(q.x,q.y) else path.lineTo(q.x,q.y)}
                paint.style=android.graphics.Paint.Style.STROKE
                paint.strokeCap=android.graphics.Paint.Cap.ROUND
                val col=if(dim) Color.LTGRAY else pink
                for(layer in 0..2){
                    paint.strokeWidth=when(layer){0->15f;1->6f;else->1.8f}
                    paint.color=Color.argb(when(layer){0->35;1->125;else->230},Color.red(col),Color.green(col),Color.blue(col))
                    c.drawPath(path,paint)
                }
            }
        }
        if(secondaryOn){
            // Visible cutaway rotor disks on turbine and alternator; illustrative rotation.
            fun rotor(cx:Float,cy:Float,cz:Float,r:Float,kind:String){
                val center=project(P3(cx,cy,cz))
                val selectedRotor=selected==kind
                val col=if(selectedRotor) Color.CYAN else Color.rgb(190,201,211)
                paint.style=android.graphics.Paint.Style.STROKE
                paint.strokeWidth=2f
                for(i in 0 until 12){
                    val a=2*PI*i/12+phase*5
                    val p=project(P3(cx+(r*cos(a)).toFloat(),cy,cz+(r*sin(a)).toFloat()))
                    val q=project(P3(cx+(r*.38*cos(a+.42)).toFloat(),cy,cz+(r*.38*sin(a+.42)).toFloat()))
                    paint.color=col;c.drawLine(q.x,q.y,p.x,p.y,paint)
                }
                paint.style=android.graphics.Paint.Style.FILL
                paint.color=if(selectedRotor) Color.CYAN else Color.GRAY
                c.drawCircle(center.x,center.y,3f,paint)
            }
            rotor(1.15f,-1.03f,0f,.20f,"turbine")
            rotor(.72f,-1.58f,0f,.13f,"generator")
        }
        textPaint.textSize=11f;textPaint.typeface=android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(when(architecture){0->"TOKAMAK";1->"STELLARATOR";else->"FRC"}+" • GÉOMÉTRIE 3D",12f,18f,textPaint)
        textPaint.textSize=9f;textPaint.typeface=android.graphics.Typeface.DEFAULT
        c.drawText("Glisser : orbite • Pincer : zoom • Coupe / éclaté",12f,height-12f,textPaint)
        drawSelectionOverlay(c,if(selectedCount>0)selectedX/selectedCount else width*.5f,if(selectedCount>0)selectedY/selectedCount else height*.35f,selectedCount>0)
    }
    private fun hitTest(x:Float,y:Float){
        var best=Float.MAX_VALUE
        var hit="plasma"
        for(f in faces){
            val pts=f.points.map{project(it)}
            val cx=pts.map{it.x}.average().toFloat()
            val cy=pts.map{it.y}.average().toFloat()
            val d=hypot(cx-x,cy-y)
            if(d<best){best=d;hit=when(f.kind){
                "plasma","plasma-end"->"plasma"
                "magnets","poloidal","trim","formation","coil-cooling","solenoid"->"magnets"
                "pump","pump-motor","coupling"->"pump"
                "exchanger","exchanger-fins","tube-bundle"->"exchanger"
                "secondary"->"secondary"
                "turbine","turbine-casing"->"turbine"
                "generator","alternator"->"generator"
                "direct"->"direct"
                "primary","valve","valve-handle"->"primary"
                "heating","injector"->"heating"
                "divertor"->"divertor"
                else->"vessel"
            }}
        }
        if(best<65f)onPartSelected?.invoke(hit)
    }
    private fun pinchDistance(e:MotionEvent):Float{val dx=e.getX(0)-e.getX(1);val dy=e.getY(0)-e.getY(1);return sqrt(dx*dx+dy*dy).coerceAtLeast(1f)}
    override fun onTouchEvent(e:MotionEvent):Boolean{
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{removeCallbacks(inertia);velocityX=0f;velocityY=0f;oldX=e.x;oldY=e.y;downX=e.x;downY=e.y;lastMoveTime=System.nanoTime();touchMoved=false;return true}
            MotionEvent.ACTION_POINTER_DOWN->{if(e.pointerCount>1)pinch=pinchDistance(e);touchMoved=true;return true}
            MotionEvent.ACTION_MOVE->{
                if(hypot(e.x-downX,e.y-downY)>8f)touchMoved=true
                if(e.pointerCount>1){
                    val d=pinchDistance(e)
                    if(pinch>0f)zoom=(zoom*d/pinch).coerceIn(.55f,2.4f)
                    pinch=d; velocityX=0f;velocityY=0f
                } else {
                    val dx=e.x-oldX;val dy=e.y-oldY
                    yaw+=dx*.0095f
                    val pitchDelta=-dy*.0095f
                    pitch=(pitch+pitchDelta).coerceIn(-1.1f,1.1f)
                    val now=System.nanoTime()
                    val dt=((now-lastMoveTime)/1.0e9f).coerceIn(.008f,.05f)
                    velocityX=(dx*.0095f/dt*.016f).coerceIn(-.12f,.12f)
                    velocityY=(pitchDelta/dt*.016f).coerceIn(-.12f,.12f)
                    lastMoveTime=now
                }
                oldX=e.x;oldY=e.y;postInvalidateOnAnimation();return true
            }
            MotionEvent.ACTION_POINTER_UP->{pinch=0f;return true}
            MotionEvent.ACTION_UP->{pinch=0f;if(!touchMoved)hitTest(e.x,e.y) else post(inertia);return true}
        };return true
    }
}
