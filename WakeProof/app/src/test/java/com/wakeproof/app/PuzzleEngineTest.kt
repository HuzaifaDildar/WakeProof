package com.wakeproof.app

import com.wakeproof.app.domain.Difficulty
import com.wakeproof.app.domain.PuzzleEngine
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PuzzleEngineTest {
    @Test fun solvedBoardIsSolvedAndSolvable() {
        for (n in 2..4) {
            val s = PuzzleEngine.solved(n)
            assertTrue(PuzzleEngine.isSolved(s)); assertTrue(PuzzleEngine.isSolvable(s, n))
        }
    }

    @Test fun everyGeneratedPuzzleIsSolvableUnsolvedAndHardEnough() {
        val rnd = Random(42)
        for (d in Difficulty.entries) repeat(300) {
            val t = PuzzleEngine.generate(d, rnd)
            assertEquals(d.size * d.size, t.size)
            assertFalse("starts solved: $d", PuzzleEngine.isSolved(t))
            assertTrue("unsolvable: ${t.toList()}", PuzzleEngine.isSolvable(t, d.size))
            assertTrue("too easy: $d ${PuzzleEngine.manhattan(t, d.size)}", PuzzleEngine.manhattan(t, d.size) >= d.minManhattan)
            assertEquals((0 until d.size * d.size).toList(), t.sorted())
        }
    }

    @Test fun unsolvableBoardsAreDetected() {
        assertFalse(PuzzleEngine.isSolvable(intArrayOf(2, 1, 3, 4, 5, 6, 7, 8, 0), 3)) // one swap
        assertFalse(PuzzleEngine.isSolvable(intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 0).also { it[0] = 2; it[1] = 1 }, 3))
        assertFalse(PuzzleEngine.isSolvable(intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 14, 0), 4))
        assertTrue(PuzzleEngine.isSolvable(intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 0, 15), 4))
    }

    @Test fun invalidMovesAreRejected() {
        val b = intArrayOf(1, 2, 3, 4, 5, 6, 7, 0, 8)
        assertNull(PuzzleEngine.move(b, 0))      // not adjacent
        assertNull(PuzzleEngine.move(b, 2))      // not adjacent
        assertNull(PuzzleEngine.move(b, 7))      // tapping the blank
        assertNull(PuzzleEngine.move(b, 99))
        assertNull(PuzzleEngine.move(b, -1))
        assertNull(PuzzleEngine.move(b, 3))      // diagonal-ish, not adjacent
    }

    @Test fun validMoveSwapsTileWithBlankAndDoesNotMutateInput() {
        val b = intArrayOf(1, 2, 3, 4, 5, 6, 7, 0, 8)
        val n = PuzzleEngine.move(b, 8)!!
        assertArrayEquals(intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 0), n)
        assertArrayEquals(intArrayOf(1, 2, 3, 4, 5, 6, 7, 0, 8), b)
        assertTrue(PuzzleEngine.isSolved(n))
    }

    @Test fun legalMovesPreserveSolvability() {
        val rnd = Random(7)
        var t = PuzzleEngine.generate(Difficulty.HARD, rnd)
        repeat(500) {
            val blank = t.indexOf(0)
            val idx = PuzzleEngine.neighbors(blank, 3).random(rnd)
            t = PuzzleEngine.move(t, idx)!!
            assertTrue(PuzzleEngine.isSolvable(t, 3))
        }
    }

    @Test fun encodeDecodeRoundTrip() {
        val t = PuzzleEngine.generate(Difficulty.EXTREME, Random(1))
        assertArrayEquals(t, PuzzleEngine.decode(PuzzleEngine.encode(t)))
    }

    @Test fun puzzlesDifferBetweenSessions() {
        val a = PuzzleEngine.generate(Difficulty.NORMAL, Random(1))
        val b = PuzzleEngine.generate(Difficulty.NORMAL, Random(2))
        assertFalse(a.contentEquals(b))
    }
}
