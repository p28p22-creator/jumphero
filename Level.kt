package com.example.jumphero

class Coin(val x: Float, val y: Float) {
    var taken = false
}

class Enemy(var x: Float, var y: Float) {
    var vx = -1.6f
    var alive = true
    val w = 0.85f
    val h = 0.8f
}

class Level(val cols: Int, val rows: Int) {
    val solid = Array(rows) { BooleanArray(cols) }
    val coins = ArrayList<Coin>()
    val enemies = ArrayList<Enemy>()
    var flagX = 0

    fun isSolid(tx: Int, ty: Int): Boolean {
        if (tx < 0 || tx >= cols) return true
        if (ty < 0 || ty >= rows) return false
        return solid[ty][tx]
    }
}

object Levels {
    const val COUNT = 3
    private const val ROWS = 12
    private const val GROUND_TOP = 10

    private fun row(x: Int, y: Int, n: Int): List<IntArray> = List(n) { intArrayOf(x + it, y) }

    // gaps: ستون‌هایی که زمین ندارند
    // plats: [x, y, طول]
    private fun build(
        cols: Int,
        gaps: List<IntRange>,
        plats: List<IntArray>,
        coins: List<IntArray>,
        enemyCols: List<Int>
    ): Level {
        val lv = Level(cols, ROWS)
        for (x in 0 until cols) {
            if (gaps.none { x in it }) {
                lv.solid[GROUND_TOP][x] = true
                lv.solid[GROUND_TOP + 1][x] = true
            }
        }
        for (p in plats) {
            for (i in 0 until p[2]) lv.solid[p[1]][p[0] + i] = true
        }
        for (c in coins) lv.coins.add(Coin(c[0] + 0.5f, c[1] + 0.5f))
        for (x in enemyCols) lv.enemies.add(Enemy(x.toFloat(), GROUND_TOP - 0.8f))
        lv.flagX = cols - 5
        return lv
    }

    fun make(index: Int): Level = when (index) {
        0 -> build(
            cols = 110,
            gaps = listOf(22..24, 48..51, 75..77),
            plats = listOf(
                intArrayOf(14, 7, 3), intArrayOf(30, 7, 4), intArrayOf(36, 5, 3),
                intArrayOf(56, 7, 3), intArrayOf(62, 5, 4), intArrayOf(84, 7, 5)
            ),
            coins = listOf(
                row(14, 6, 3), row(30, 6, 4), row(36, 4, 3), row(56, 6, 3),
                row(62, 4, 4), row(84, 6, 5), row(40, 9, 3), row(100, 9, 4)
            ).flatten(),
            enemyCols = listOf(18, 33, 42, 58, 68, 82, 92)
        )
        1 -> build(
            cols = 130,
            gaps = listOf(18..20, 34..37, 52..54, 70..74, 92..94, 108..110),
            plats = listOf(
                intArrayOf(12, 7, 2), intArrayOf(24, 7, 3), intArrayOf(28, 5, 3),
                intArrayOf(40, 7, 3), intArrayOf(44, 5, 3), intArrayOf(58, 7, 2),
                intArrayOf(62, 5, 2), intArrayOf(66, 7, 2), intArrayOf(78, 6, 3),
                intArrayOf(82, 4, 3), intArrayOf(98, 7, 4), intArrayOf(114, 7, 3)
            ),
            coins = listOf(
                row(12, 6, 2), row(24, 6, 3), row(28, 4, 3), row(40, 6, 3),
                row(44, 4, 3), row(62, 4, 2), row(78, 5, 3), row(82, 3, 3),
                row(98, 6, 4), row(114, 6, 3), row(35, 8, 2), row(72, 8, 2)
            ).flatten(),
            enemyCols = listOf(15, 27, 41, 46, 56, 64, 80, 88, 100, 104, 118)
        )
        else -> build(
            cols = 150,
            gaps = listOf(16..18, 30..33, 46..49, 62..66, 80..83, 96..99, 112..116, 128..130),
            plats = listOf(
                intArrayOf(10, 7, 3), intArrayOf(20, 7, 2), intArrayOf(24, 5, 3),
                intArrayOf(34, 7, 3), intArrayOf(38, 5, 2), intArrayOf(50, 7, 2),
                intArrayOf(54, 5, 2), intArrayOf(58, 3, 2), intArrayOf(68, 7, 3),
                intArrayOf(72, 5, 3), intArrayOf(84, 7, 2), intArrayOf(88, 5, 2),
                intArrayOf(100, 7, 3), intArrayOf(104, 5, 3), intArrayOf(118, 7, 2),
                intArrayOf(122, 5, 2), intArrayOf(134, 7, 4)
            ),
            coins = listOf(
                row(10, 6, 3), row(24, 4, 3), row(38, 4, 2), row(54, 4, 2),
                row(58, 2, 2), row(72, 4, 3), row(88, 4, 2), row(104, 4, 3),
                row(122, 4, 2), row(134, 6, 4), row(31, 8, 2), row(64, 8, 2)
            ).flatten(),
            enemyCols = listOf(13, 22, 28, 36, 42, 44, 52, 60, 70, 76, 86, 92, 102, 108, 120, 124, 138)
        )
    }
}
