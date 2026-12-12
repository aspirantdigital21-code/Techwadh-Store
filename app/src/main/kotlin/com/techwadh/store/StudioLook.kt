package com.techwadh.store

data class StudioLook(val background: Int = 0xff101a32.toInt(), val first: Int = 0xff43e3d0.toInt(),
    val second: Int = 0xff6564ff.toInt(), val style: Int = 0, val backdrop: Int = 1) {
    companion object {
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
