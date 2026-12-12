package com.techwadh.store

data class StudioLook(val background: Int = 0xff101a32.toInt(), val first: Int = 0xff43e3d0.toInt(),
    val second: Int = 0xff6564ff.toInt(), val style: Int = 0, val backdrop: Int = 1) {
    companion object {
        val quickLooks = listOf(
            "Cyber Neon" to StudioLook(0xff080b18.toInt(),0xff16f9ce.toInt(),0xff7147ff.toInt(),3,1),
            "Royal Gold" to StudioLook(0xff19150e.toInt(),0xffffcf61.toInt(),0xff9e6b23.toInt(),0,1),
            "Ocean Glass" to StudioLook(0xff073e4b.toInt(),0xff83ffee.toInt(),0xff2584bc.toInt(),2,2),
            "Candy Pop" to StudioLook(0xff421b40.toInt(),0xffff8cc9.toInt(),0xffaa87ff.toInt(),0,2),
            "Minimal White" to StudioLook(0xffe9e2d6.toInt(),0xff555b70.toInt(),0xff169aab.toInt(),1,0),
            "Emerald" to StudioLook(0xff09241d.toInt(),0xffaaff59.toInt(),0xff16885f.toInt(),0,1))
        val palettes = listOf(
            0xff43e3d0.toInt() to 0xff6564ff.toInt(), 0xffffba64.toInt() to 0xffe54b91.toInt(),
            0xffc9ff79.toInt() to 0xff16a3cc.toInt(), 0xfff2d5a3.toInt() to 0xffa57235.toInt(),
            0xffeeeeff.toInt() to 0xff8b9cb9.toInt(), 0xfffa76da.toInt() to 0xff753dff.toInt())
        val backgrounds = listOf("Obsidian" to 0xff080b12.toInt(), "Midnight" to 0xff101a32.toInt(),
            "Deep ocean" to 0xff073e4b.toInt(), "Plum" to 0xff381b45.toInt(),
            "Ivory" to 0xffe9e2d6.toInt(), "Charcoal" to 0xff30343d.toInt())
        val styles = listOf("Sculpted", "Matte", "Glass", "Neon", "Outline")
        val backdrops = listOf("Solid", "Studio glow", "Gradient", "Grid")
    }
}
