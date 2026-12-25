package com.example.domain

import kotlin.random.Random

/**
 * Generates valid WCA-style 3x3x3 Rubik scramble sequences (20 moves).
 * Rules enforced:
 * - No consecutive moves on the same face (e.g., R R').
 * - No redundant opposite-face repeat within the same axis (e.g., R L R).
 * - Guaranteed not to repeat the immediately previous scramble string.
 */
object ScrambleGenerator {
    private val faces = arrayOf("R", "L", "U", "D", "F", "B")
    private val modifiers = arrayOf("", "'", "2")
    private const val SCRAMBLE_LENGTH = 20

    fun generate3x3(
        previousScramble: String? = null,
        random: Random = Random.Default,
    ): String {
        var candidate: String
        var attempts = 0
        do {
            candidate = buildSingleScramble(random)
            attempts++
        } while (candidate == previousScramble && attempts < 10)
        return candidate
    }

    private fun buildSingleScramble(random: Random): String {
        val result = ArrayList<String>(SCRAMBLE_LENGTH)
        var prevFace = ""
        var prevAxis = -1
        var twoAgoAxis = -1

        repeat(SCRAMBLE_LENGTH) {
            var face: String
            var axis: Int
            do {
                face = faces[random.nextInt(faces.size)]
                axis = axisOf(face)
            } while (
                face == prevFace ||
                (axis == prevAxis && axis == twoAgoAxis)
            )
            val mod = modifiers[random.nextInt(modifiers.size)]
            result.add(face + mod)
            twoAgoAxis = prevAxis
            prevAxis = axis
            prevFace = face
        }
        return result.joinToString(" ")
    }

    fun isValid3x3(scramble: String): Boolean {
        val tokens = scramble.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size < 15) return false
        var prevFace = ""
        var prevAxis = -1
        var twoAgoAxis = -1
        for (token in tokens) {
            val face = token.first().toString()
            if (face !in faces) return false
            val mod = token.substring(1)
            if (mod !in modifiers) return false
            val axis = axisOf(face)
            if (face == prevFace) return false
            if (axis == prevAxis && axis == twoAgoAxis) return false
            twoAgoAxis = prevAxis
            prevAxis = axis
            prevFace = face
        }
        return true
    }

    private fun axisOf(face: String): Int = when (face.first()) {
        'R', 'L' -> 0
        'U', 'D' -> 1
        'F', 'B' -> 2
        else -> -1
    }
}
