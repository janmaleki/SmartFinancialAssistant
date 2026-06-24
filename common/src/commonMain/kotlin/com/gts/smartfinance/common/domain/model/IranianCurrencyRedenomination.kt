package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

object IranianCurrencyRedenomination {
    private const val OLD_RIAL_PER_NEW_RIAL = 10_000L
    private const val OLD_RIAL_PER_OLD_TOMAN = 10L

    fun oldRialToNewRial(oldRialMinor: Long): CurrencyConversionResult {
        return divideWithRemainder(
            sourceAmountMinor = oldRialMinor,
            sourceCurrency = CurrencyCode.IRR_OLD,
            targetCurrency = CurrencyCode.IRR_NEW,
            divisor = OLD_RIAL_PER_NEW_RIAL,
        )
    }

    fun newRialToOldRial(newRialMinor: Long): CurrencyConversionResult {
        return CurrencyConversionResult(
            sourceMoney = Money(newRialMinor, CurrencyCode.IRR_NEW),
            convertedMoney = Money(newRialMinor * OLD_RIAL_PER_NEW_RIAL, CurrencyCode.IRR_OLD),
            remainder = Money(0L, CurrencyCode.IRR_NEW),
            divisor = OLD_RIAL_PER_NEW_RIAL,
        )
    }

    fun oldTomanToOldRial(oldTomanMinor: Long): CurrencyConversionResult {
        return CurrencyConversionResult(
            sourceMoney = Money(oldTomanMinor, CurrencyCode.IRT_OLD),
            convertedMoney = Money(oldTomanMinor * OLD_RIAL_PER_OLD_TOMAN, CurrencyCode.IRR_OLD),
            remainder = Money(0L, CurrencyCode.IRT_OLD),
            divisor = OLD_RIAL_PER_OLD_TOMAN,
        )
    }

    fun oldRialToOldToman(oldRialMinor: Long): CurrencyConversionResult {
        return divideWithRemainder(
            sourceAmountMinor = oldRialMinor,
            sourceCurrency = CurrencyCode.IRR_OLD,
            targetCurrency = CurrencyCode.IRT_OLD,
            divisor = OLD_RIAL_PER_OLD_TOMAN,
        )
    }

    private fun divideWithRemainder(
        sourceAmountMinor: Long,
        sourceCurrency: CurrencyCode,
        targetCurrency: CurrencyCode,
        divisor: Long,
    ): CurrencyConversionResult {
        return CurrencyConversionResult(
            sourceMoney = Money(sourceAmountMinor, sourceCurrency),
            convertedMoney = Money(sourceAmountMinor / divisor, targetCurrency),
            remainder = Money(sourceAmountMinor % divisor, sourceCurrency),
            divisor = divisor,
        )
    }
}

@Summary("Structured currency conversion result that exposes any remainder.")
@Serializable
data class CurrencyConversionResult(
    @Summary("Original money amount before conversion.")
    val sourceMoney: Money,
    @Summary("Converted whole-unit money amount.")
    val convertedMoney: Money,
    @Summary("Unconverted remainder in the source currency.")
    val remainder: Money,
    @Summary("Conversion divisor used for this result.")
    val divisor: Long,
) {
    val isExact: Boolean
        get() = remainder.amountMinor == 0L

    init {
        require(divisor > 0L) { "divisor must be positive" }
    }
}
