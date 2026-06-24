package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

@Summary("Exact decimal amount represented by an integer value and scale.")
@Serializable
data class DecimalAmount(
    @Summary("Exact integer value before applying decimal scale.")
    val unscaledValue: Long,
    @Summary("Number of fractional digits applied to unscaledValue.")
    val scale: Int,
) : Comparable<DecimalAmount> {
    init {
        require(scale >= 0) { "scale must be zero or greater" }
    }

    val isZero: Boolean
        get() = unscaledValue == 0L

    val isPositive: Boolean
        get() = unscaledValue > 0L

    val isNegative: Boolean
        get() = unscaledValue < 0L

    override fun compareTo(other: DecimalAmount): Int {
        require(scale == other.scale) { "DecimalAmount comparison requires matching scales" }
        return unscaledValue.compareTo(other.unscaledValue)
    }

    fun toPlainString(): String {
        if (scale == 0) return unscaledValue.toString()

        val sign = if (unscaledValue < 0) "-" else ""
        val digits = absoluteDigits()
        val paddedDigits = digits.padStart(scale + 1, '0')
        val wholePart = paddedDigits.dropLast(scale)
        val fractionalPart = paddedDigits.takeLast(scale)
        return "$sign$wholePart.$fractionalPart"
    }

    private fun absoluteDigits(): String {
        return if (unscaledValue == Long.MIN_VALUE) {
            "9223372036854775808"
        } else {
            kotlin.math.abs(unscaledValue).toString()
        }
    }

    companion object {
        val ZERO = DecimalAmount(unscaledValue = 0L, scale = 0)

        fun fromWhole(value: Long): DecimalAmount {
            return DecimalAmount(unscaledValue = value, scale = 0)
        }
    }
}
