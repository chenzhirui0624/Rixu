package cn.rixu.daily
import kotlin.math.*

internal const val CREAM=0xffe0ac
internal const val FUR=0xf9d8a7
internal const val MUFF=0x5b3830
internal const val BROWN=0x3b2729
internal const val GOLD=0xf9bf49
internal const val GLOW=0xffe795
internal const val RED=0xd84f37
internal const val JADE=0x288e81
/** Independent accessories. The body is a single surface in Siamese.kt. */
internal class CatModel(val rig:RigParts=RigParts(1800)) {
    val shade=rig.part{
        fx=4f;disk(0f,0f,0f,.54f,.88f,0x212020,32)
    }
}
