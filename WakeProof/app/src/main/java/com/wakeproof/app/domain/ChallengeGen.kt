package com.wakeproof.app.domain

import kotlin.random.Random

data class Challenge(val type: String, val prompt: String, val answer: String, val data: String)

object ChallengeGen {
    const val MATH = "MATH"
    const val CODE = "CODE"
    const val TAP = "TAP"
    const val MINI = "MINI"
    val TYPES = listOf(MATH, CODE, TAP, MINI)

    fun generate(rnd: Random = Random.Default, avoid: String = ""): Challenge {
        val type = TYPES.filter { it != avoid }.random(rnd)
        return when (type) {
            MATH -> {
                val a = rnd.nextInt(12, 50); val b = rnd.nextInt(3, 10); val c = rnd.nextInt(11, 41)
                Challenge(MATH, "$a × $b + $c = ?", (a * b + c).toString(), "")
            }
            CODE -> {
                val code = (1..5).joinToString("") { rnd.nextInt(10).toString() }
                Challenge(CODE, "Type this code: $code", code, "")
            }
            TAP -> {
                val perm = (1..6).shuffled(rnd)
                Challenge(TAP, "Tap the numbers 1 to 6 in order", "", perm.joinToString(","))
            }
            else -> {
                val t = PuzzleEngine.generate(Difficulty.EASY, rnd)
                Challenge(MINI, "Solve the mini puzzle", "", PuzzleEngine.encode(t))
            }
        }
    }

    fun checkText(c: Challenge, input: String) = c.answer.isNotEmpty() && input.trim() == c.answer
}
