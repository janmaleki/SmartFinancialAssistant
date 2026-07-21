package com.gts.smartfinance.common.domain.calculator

import androidx.compose.material3.ModalBottomSheet
import com.gts.smartfinance.common.domain.model.CurrencyCode
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FixedIncomeBenchmarkCalculatorTest {


    @Test
    fun zeroHoldingDaysReturnsNoProfit() {
        val result = calculateSuccess(
            initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
            holdingDays = 0,
        )

        assertEquals(Money(0L, CurrencyCode.IRT_OLD), result.profit)
        assertEquals(Money(100_000L, CurrencyCode.IRT_OLD), result.finalValue)
    }

    @Test
    fun positiveHoldingDaysCalculatesSimpleProratedProfit() {
        val result = calculateSuccess(
            initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount(unscaledValue = 12L, scale = 2),
            holdingDays = 30,
        )

        assertEquals(Money(986L, CurrencyCode.IRT_OLD), result.profit)
        assertEquals(Money(100_986L, CurrencyCode.IRT_OLD), result.finalValue)
    }

    @Test
    fun thirtyPercentAnnualReturnForFullYearReturnsThirtyPercentProfit() {
        val result = calculateSuccess(
            initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
            holdingDays = 365,
        )

        assertEquals(Money(30_000L, CurrencyCode.IRT_OLD), result.profit)
        assertEquals(Money(130_000L, CurrencyCode.IRT_OLD), result.finalValue)
    }

    @Test
    fun thirtyPercentAnnualReturnForHalfYearUses365DayBasis() {
        val result = calculateSuccess(
            initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
            holdingDays = 182,
        )

        assertEquals(Money(14_958L, CurrencyCode.IRT_OLD), result.profit)
        assertEquals(Money(114_958L, CurrencyCode.IRT_OLD), result.finalValue)
    }

    @Test
    fun nonPositiveInitialInvestmentIsRejected() {
        val zeroResult = calculateFailure(
            initialInvestment = Money(0L, CurrencyCode.IRT_OLD),
        )
        val negativeResult = calculateFailure(
            initialInvestment = Money(-1L, CurrencyCode.IRT_OLD),
        )

        assertEquals(BenchmarkValidationErrorCode.NON_POSITIVE_INITIAL_INVESTMENT, zeroResult.errors.single().code)
        assertEquals(BenchmarkValidationErrorCode.NON_POSITIVE_INITIAL_INVESTMENT, negativeResult.errors.single().code)
    }

    @Test
    fun negativeAnnualReturnRateIsRejected() {
        val result = calculateFailure(
            annualReturnRate = DecimalAmount(unscaledValue = -1L, scale = 2),
        )

        assertEquals(BenchmarkValidationErrorCode.NEGATIVE_ANNUAL_RETURN_RATE, result.errors.single().code)
    }

    @Test
    fun negativeHoldingDaysIsRejected() {
        val result = calculateFailure(
            holdingDays = -1,
        )

        assertEquals(BenchmarkValidationErrorCode.NEGATIVE_HOLDING_DAYS, result.errors.single().code)
    }

    @Test
    fun truncationWarningIsEmittedWhenPrecisionIsLost() {
        val result = calculateSuccess(
            initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
            holdingDays = 1,
        )

        assertEquals(Money(82L, CurrencyCode.IRT_OLD), result.profit)
        assertTrue(
            result.warnings.any {
                it.code == BenchmarkWarningCode.PROFIT_TRUNCATED_TO_MINOR_UNITS
            },
        )
    }

    @Test
    fun arithmeticOverflowReturnsValidationFailure() {
        val result = calculateFailure(
            initialInvestment = Money(Long.MAX_VALUE, CurrencyCode.IRT_OLD),
            annualReturnRate = DecimalAmount.fromWhole(1L),
            holdingDays = 365,
        )

        assertEquals(BenchmarkValidationErrorCode.ARITHMETIC_OVERFLOW, result.errors.single().code)
    }

    private fun calculateSuccess(
        initialInvestment: Money = Money(100_000L, CurrencyCode.IRT_OLD),
        annualReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 30L, scale = 2),
        holdingDays: Int = 365,
    ): FixedIncomeBenchmarkResult.Success {
        return when (
            val result = FixedIncomeBenchmarkCalculator.calculate(
                FixedIncomeBenchmarkInput(
                    initialInvestment = initialInvestment,
                    annualReturnRate = annualReturnRate,
                    holdingDays = holdingDays,
                ),
            )
        ) {
            is FixedIncomeBenchmarkResult.Success -> result
            is FixedIncomeBenchmarkResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun calculateFailure(
        initialInvestment: Money = Money(100_000L, CurrencyCode.IRT_OLD),
        annualReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 30L, scale = 2),
        holdingDays: Int = 365,
    ): FixedIncomeBenchmarkResult.ValidationFailure {
        return when (
            val result = FixedIncomeBenchmarkCalculator.calculate(
                FixedIncomeBenchmarkInput(
                    initialInvestment = initialInvestment,
                    annualReturnRate = annualReturnRate,
                    holdingDays = holdingDays,
                ),
            )
        ) {
            is FixedIncomeBenchmarkResult.Success -> error("Expected validation failure, got $result")
            is FixedIncomeBenchmarkResult.ValidationFailure -> result
        }
    }
}
