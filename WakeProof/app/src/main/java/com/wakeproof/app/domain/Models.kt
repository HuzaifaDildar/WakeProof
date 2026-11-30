package com.wakeproof.app.domain

enum class AlarmState {
    IDLE, SCHEDULED, RINGING, WAITING_FOR_UNLOCK, WAITING_FOR_PUZZLE, PUZZLE_IN_PROGRESS,
    VERIFICATION_PENDING, VERIFICATION_IN_PROGRESS, VERIFICATION_FAILED, RINGING_AGAIN,
    COMPLETED, EMERGENCY_DISMISSED, INTERRUPTED
}

enum class Difficulty(val size: Int, val label: String, val walk: Int, val minManhattan: Int) {
    EASY(2, "Easy (2×2)", 12, 2),
    NORMAL(3, "Normal (3×3)", 40, 10),
    HARD(3, "Hard (3×3)", 90, 15),
    EXTREME(4, "Extreme (4×4)", 150, 24);

    companion object {
        fun of(name: String): Difficulty = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

object Days {
    val SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    const val EVERY_DAY = 127
    fun describe(mask: Int): String = when {
        mask == 0 -> "Once"
        mask == EVERY_DAY -> "Every day"
        mask == 31 -> "Weekdays"
        mask == 96 -> "Weekends"
        else -> SHORT.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(", ")
    }
}
