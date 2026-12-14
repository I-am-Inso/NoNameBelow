package com.nonamebelow.bot.automation
import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.InflaterInputStream
import kotlin.math.sqrt

/** Local screenshot-derived template matching. Correlation scores are similarity, not probability. */
class DungeonEntryTemplateMatcher {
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
    private const val DATA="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"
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
