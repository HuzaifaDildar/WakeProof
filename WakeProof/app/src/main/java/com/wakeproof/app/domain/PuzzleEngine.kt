package com.wakeproof.app.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** Sliding-tile puzzle logic. Tiles are row-major; 0 is the empty cell; solved = 1..n²-1,0. */
object PuzzleEngine {
    fun sizeOf(t: IntArray): Int = sqrt(t.size.toDouble()).roundToInt()

    fun solved(size: Int): IntArray = IntArray(size * size) { if (it == size * size - 1) 0 else it + 1 }

    fun isSolved(t: IntArray): Boolean = t.contentEquals(solved(sizeOf(t)))

    fun inversions(t: IntArray): Int {
        var inv = 0
        for (i in t.indices) for (j in i + 1 until t.size) {
            if (t[i] != 0 && t[j] != 0 && t[i] > t[j]) inv++
        }
        return inv
    }

    /** Standard solvability test for a blank-bottom-right goal. */
    fun isSolvable(t: IntArray, size: Int = sizeOf(t)): Boolean {
        val inv = inversions(t)
        return if (size % 2 == 1) inv % 2 == 0
        else {
            val blankRowFromBottom = size - t.indexOf(0) / size
            (inv + blankRowFromBottom) % 2 == 1
        }
    }

    fun manhattan(t: IntArray, size: Int = sizeOf(t)): Int {
        var d = 0
        for ((idx, v) in t.withIndex()) {
            if (v == 0) continue
            val target = v - 1
            d += abs(idx / size - target / size) + abs(idx % size - target % size)
        }
        return d
    }

    fun neighbors(index: Int, size: Int): List<Int> {
        val r = index / size
        val c = index % size
        val out = ArrayList<Int>(4)
        if (r > 0) out += index - size
        if (r < size - 1) out += index + size
        if (c > 0) out += index - 1
        if (c < size - 1) out += index + 1
        return out
    }

    /** Returns the new board if tapping [index] is a legal move, otherwise null. */
    fun move(t: IntArray, index: Int, size: Int = sizeOf(t)): IntArray? {
        if (index !in t.indices) return null
        val blank = t.indexOf(0)
        if (index == blank) return null
        if (index !in neighbors(blank, size)) return null
        val out = t.copyOf()
        out[blank] = out[index]
        out[index] = 0
        return out
    }

    /**
     * Generates a board by a random walk of legal moves from the solved state (so it is always
     * solvable), then verifies it is not solved and meets the difficulty's minimum Manhattan distance.
     */
    fun generate(d: Difficulty, rnd: Random = Random.Default): IntArray {
        val n = d.size
        var last: IntArray = solved(n)
        repeat(2000) {
            val t = solved(n)
            var blank = t.indexOf(0)
            var prev = -1
            // On 2x2 a no-backtrack walk is forced around a 12-state cycle (12 steps = solved), so use a short random walk.
            val steps = if (n == 2) rnd.nextInt(4, 9) else d.walk
            repeat(steps) {
                val options = neighbors(blank, n).filter { it != prev }
                val pick = options[rnd.nextInt(options.size)]
                t[blank] = t[pick]
                t[pick] = 0
                prev = blank
                blank = pick
            }
            last = t
            if (!isSolved(t) && isSolvable(t, n) && manhattan(t, n) >= d.minManhattan) return t
        }
        // Extremely unlikely fallback: any unsolved, solvable board.
        if (isSolved(last)) PuzzleEngine.move(last, last.indexOf(0) - 1)?.let { last = it }
        return last
    }

    fun encode(t: IntArray): String = t.joinToString(",")
    fun decode(s: String): IntArray = s.split(",").map { it.trim().toInt() }.toIntArray()
}
