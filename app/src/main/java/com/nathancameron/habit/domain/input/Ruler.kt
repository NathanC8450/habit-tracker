package com.nathancameron.habit.domain.input

import com.nathancameron.habit.domain.game.HeightUnit
import com.nathancameron.habit.domain.game.Units
import com.nathancameron.habit.domain.game.WeightUnit

/**
 * A ruler slider's scale, counted in whole ticks so dragging always lands on a real value.
 * The UI only knows ticks; these functions convert to and from what we store (cm, kg).
 */
data class RulerScale(
    val min: Int,
    val max: Int,
    /** A longer tick every N ticks. */
    val majorEvery: Int,
    /** A number under the ruler every N ticks. */
    val labelEvery: Int,
    /** The big readout, as (number, unit) pairs: [("5", "ft"), ("11", "in")]. */
    val parts: (Int) -> List<Pair<String, String>>,
    /** The short label under a major tick. */
    val tickLabel: (Int) -> String,
) {
    fun clamp(tick: Int): Int = tick.coerceIn(min, max)
    fun format(tick: Int): String = parts(tick).joinToString(" ") { (n, u) -> "$n $u" }
}

object Rulers {
    fun height(unit: HeightUnit): RulerScale = when (unit) {
        HeightUnit.CM -> RulerScale(
            min = 100, max = 230, majorEvery = 5, labelEvery = 10,
            parts = { listOf(it.toString() to "cm") }, tickLabel = { it.toString() },
        )
        // One tick per inch; a label at every whole foot.
        HeightUnit.FT_IN -> RulerScale(
            min = 39, max = 90, majorEvery = 6, labelEvery = 12,
            parts = { listOf((it / 12).toString() to "ft", (it % 12).toString() to "in") },
            tickLabel = { "${it / 12}′" },
        )
    }

    fun heightTicks(cm: Int, unit: HeightUnit): Int = when (unit) {
        HeightUnit.CM -> cm
        HeightUnit.FT_IN -> Units.ftInFromCm(cm).let { (f, i) -> f * 12 + i }
    }.let(height(unit)::clamp)

    fun cmFromTicks(tick: Int, unit: HeightUnit): Int = when (unit) {
        HeightUnit.CM -> tick
        HeightUnit.FT_IN -> Units.cmFromFtIn(tick / 12, tick % 12)
    }

    fun weight(unit: WeightUnit): RulerScale = when (unit) {
        // Half-kilo ticks: 30–250 kg.
        WeightUnit.KG -> RulerScale(
            min = 60, max = 500, majorEvery = 10, labelEvery = 20,
            parts = { listOf((if (it % 2 == 0) "${it / 2}" else "${it / 2}.5") to "kg") },
            tickLabel = { "${it / 2}" },
        )
        WeightUnit.LB -> RulerScale(
            min = 66, max = 550, majorEvery = 5, labelEvery = 10,
            parts = { listOf(it.toString() to "lb") }, tickLabel = { it.toString() },
        )
        // One tick per pound; a label at every whole stone.
        WeightUnit.ST_LB -> RulerScale(
            min = 66, max = 550, majorEvery = 7, labelEvery = 14,
            parts = { listOf((it / 14).toString() to "st", (it % 14).toString() to "lb") },
            tickLabel = { "${it / 14}" },
        )
    }

    fun weightTicks(kg: Double, unit: WeightUnit): Int = when (unit) {
        WeightUnit.KG -> Math.round(kg * 2).toInt()
        WeightUnit.LB, WeightUnit.ST_LB -> Units.lbFromKg(kg)
    }.let(weight(unit)::clamp)

    fun kgFromTicks(tick: Int, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> tick / 2.0
        WeightUnit.LB, WeightUnit.ST_LB -> Units.kgFromLb(tick.toDouble())
    }

    /**
     * Reads what someone typed into the fine-tune box. Accepts "," as a decimal point and
     * spare spaces. For two-part units pass both boxes. Null if it's not a number or off the scale.
     */
    fun parse(scale: RulerScale, unitStep: Int, first: String, second: String? = null): Int? {
        fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
        val a = num(first) ?: return null
        val tick = if (second == null) {
            Math.round(a * unitStep).toInt()
        } else {
            val b = if (second.isBlank()) 0.0 else num(second) ?: return null
            if (b < 0 || b >= unitStep) return null
            (a * unitStep + b).toInt()
        }
        return tick.takeIf { it in scale.min..scale.max }
    }
}
