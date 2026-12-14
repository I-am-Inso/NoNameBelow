package com.nonamebelow.bot.automation
import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.InflaterInputStream
import kotlin.math.sqrt

/** Local screenshot-derived template matching. Correlation scores are similarity, not probability. */
internal class DungeonEntryTemplateMatcher {
    data class Scores(val openPanel:Float,val lockedPanel:Float,val openDescend:Float,val lockedDescend:Float,val backButton:Float)
    fun scores(frame:ScreenFrame)=Scores(
        best(frame,PANEL,DungeonEntryTemplateBank.openPanel),
        best(frame,PANEL,listOf(DungeonEntryTemplateBank.lockedPanel)),
        best(frame,DESCEND,DungeonEntryTemplateBank.openDescend),
        best(frame,DESCEND,listOf(DungeonEntryTemplateBank.lockedDescend)),
        best(frame,BACK,DungeonEntryTemplateBank.backButtons)
    )
    private fun best(frame:ScreenFrame,roi:Roi,templates:List<ByteArray>):Float {
        var score=-1f
        for(dy in -1..1) for(dx in -1..1) {
            val candidate=sample(frame,roi.shifted(dx*0.004f,dy*0.002f))
            for(template in templates) score=maxOf(score,correlation(candidate,template))
        }
        return score.coerceIn(0f,1f)
    }
    private fun sample(frame:ScreenFrame,roi:Roi):ByteArray {
        val l=(frame.width*roi.l).toInt().coerceIn(0,frame.width-1)
        val t=(frame.height*roi.t).toInt().coerceIn(0,frame.height-1)
        val r=(frame.width*roi.r).toInt().coerceIn(l+1,frame.width)
        val b=(frame.height*roi.b).toInt().coerceIn(t+1,frame.height)
        return ByteArray(512) { index ->
            val row=index/64; val col=index%64
            val y=(t+(row+0.5f)*(b-t)/8).toInt().coerceIn(t,b-1)
            val x=(l+(col+0.5f)*(r-l)/64).toInt().coerceIn(l,r-1)
            val o=(y*frame.width+x)*4
            val red=frame.pixels[o].toInt() and 255
            val green=frame.pixels[o+1].toInt() and 255
            val blue=frame.pixels[o+2].toInt() and 255
            ((red*299+green*587+blue*114)/1000).toByte()
        }
    }
    private fun correlation(a:ByteArray,b:ByteArray):Float {
        var ma=0.0; var mb=0.0
        for(i in a.indices){ma += (a[i].toInt() and 255); mb += (b[i].toInt() and 255)}
        ma/=a.size;mb/=b.size
        var n=0.0;var va=0.0;var vb=0.0
        for(i in a.indices){val x=(a[i].toInt() and 255)-ma;val y=(b[i].toInt() and 255)-mb;n+=x*y;va+=x*x;vb+=y*y}
        val d=sqrt(va*vb)
        return if(d<=1e-9) 0f else (n/d).toFloat().coerceIn(-1f,1f)
    }
    private data class Roi(val l:Float,val t:Float,val r:Float,val b:Float){
        fun shifted(dx:Float,dy:Float)=copy(l=l+dx,r=r+dx,t=t+dy,b=b+dy)
    }
    private companion object {
        val PANEL=Roi(15f/691f,250f/1536f,676f/691f,315f/1536f)
        val DESCEND=Roi(78f/691f,1400f/1536f,616f/691f,1458f/1536f)
        val BACK=Roi(78f/691f,1460f/1536f,616f/691f,1515f/1536f)
    }
}

/** Compact 64×8 grayscale samples derived from two open and one locked user screenshots. */
internal object DungeonEntryTemplateBank {
    private const val DATA="$packed"
    private val raw:ByteArray by lazy(LazyThreadSafetyMode.PUBLICATION){
        InflaterInputStream(ByteArrayInputStream(Base64.getDecoder().decode(DATA))).use{it.readBytes()}.also{require(it.size==4608)}
    }
    private fun part(i:Int)=raw.copyOfRange(i*512,(i+1)*512)
    val openPanel by lazy{listOf(part(0),part(1))}
    val lockedPanel by lazy{part(2)}
    val openDescend by lazy{listOf(part(3),part(4))}
    val lockedDescend by lazy{part(5)}
    val backButtons by lazy{listOf(part(6),part(7),part(8))}
}
