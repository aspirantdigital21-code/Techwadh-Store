package com.techwadh.engine

/** Backward compatible packed configuration carried by existing variant fields.
 * IDs 0..13 remain preset IDs. No global mutable settings or journal format changes. */
data class ShapeDesign(val preset:Int=0,val material:Int=0,val pattern:Int=0,val movement:Int=0,val evolution:Boolean=false,val mode:Int=0){
    init{
        require(preset in 0..13 && material in materials.indices && pattern in patterns.indices && movement in directions.indices && mode in 0..5)
        require(preset!=5 || (material==0&&pattern==0&&movement==0&&!evolution&&mode==0))
    }
    fun encode()=preset or (material shl 4) or (pattern shl 8) or (movement shl 12) or (if(evolution)65536 else 0) or (mode shl 17)
    fun finishMaterial(stage:Long)=if(evolution||mode==5)1+Math.floorMod(stage*5+stage/7+material,(materials.size-1).toLong()).toInt() else material
    fun finishPattern(stage:Long)=if(evolution||mode==5)Math.floorMod(stage*3+stage/5+pattern,patterns.size.toLong()).toInt() else pattern
    companion object{
        val modes=listOf("Infinite nesting","Mixed geometry","Multi-block fusion","Reverse continuum","Double continuum","Random shape evolution")
        val materials=listOf("Studio default","Glossy ceramic","Matte satin","Polished metal","Neon emissive","Iridescent coat","Frosted opaque")
        val patterns=listOf("Fine mosaic","Large panels","Smooth surface","Radial segments","Concentric bands","Micro mosaic")
        val directions=listOf("Random all sides","Single +X","Single -X","Single +Z","Single -Z","Opposite X","Opposite Z","Four-side sequence")
        val shapeNames=listOf("Square Cube","Hexagonal Prism","Triangular Prism","Circular Disc","Octagonal Prism","Diamond Prism","Pentagonal Prism","Star Prism","Cross Block")
        val shapePresets=listOf(0,6,7,8,9,10,11,12,13)
        fun decode(value:Int):ShapeDesign{
            require(value>=0&&value ushr 20==0)
            return ShapeDesign(value and 15,(value ushr 4) and 15,(value ushr 8) and 15,(value ushr 12) and 15,(value and 65536)!=0,(value ushr 17) and 7)
        }
        fun valid(value:Int)=runCatching{decode(value)}.isSuccess
    }
}
