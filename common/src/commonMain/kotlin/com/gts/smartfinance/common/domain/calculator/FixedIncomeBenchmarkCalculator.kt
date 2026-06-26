package com.gts.smartfinance.common.domain.calculator

import com.gts.smartfinance.common.domain.annotation.Summary
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Money
import kotlinx.serialization.Serializable

private const val DAYS_IN_SIMPLE_ANNUAL_BASIS = 365L

@Summary("Input for calculating a simple fixed-income benchmark scenario.")
@Serializable
data class FixedIncomeBenchmarkInput(
    @Summary("Money amount hypothetically invested in the fixed-income benchmark.")
    val initialInvestment: Money,
    /**
     * Decimal annual return rate. For example, 0.30 means 30% annual return.
     */
    @Summary("Decimal annual return rate; 0.30 means 30%.")
    val annualReturnRate: DecimalAmount,
    @Summary("Holding period in whole days.")
    val holdingDays: Int,
)

@Summary("Calculator result for a simple fixed-income benchmark scenario.")
@Serializable
sealed class FixedIncomeBenchmarkResult {
    @Summary("Successful fixed-income benchmark calculation.")
    @Serializable
    data class Success(
        val initialInvestment: Money,
        val finalValue: Money,
        val profit: Money,
        /**
         * Decimal annual return rate. For example, 0.30 means 30% annual return.
         */
        @Summary("Decimal annual return rate; 0.30 means 30%.")
        val annualReturnRate: DecimalAmount,
        val holdingDays: Int,
        val assumptions: List<BenchmarkAssumption>,
        val warnings: List<BenchmarkWarning>,
    ) : FixedIncomeBenchmarkResult()

    @Summary("Validation failure that prevents a deterministic benchmark calculation.")
    @Serializable
    data class ValidationFailure(
        val errors: List<BenchmarkValidationError>,
    ) : FixedIncomeBenchmarkResult()
}

@Summary("Documented assumption used by the fixed-income benchmark calculator.")
@Serializable
data class BenchmarkAssumption(
    val code: BenchmarkAssumptionCode,
    val message: String,
)

@Serializable
enum class BenchmarkAssumptionCode {
    SIMPLE_DAILY_PRORATED_ANNUAL_RETURN,
    DAYS_IN_YEAR_IS_365,
    NO_COMPOUNDING,
    TAXES_AND_FEES_EXCLUDED,
}

@Summary("Non-fatal benchmark calculation warning.")
@Serializable
data class BenchmarkWarning(
    val code: BenchmarkWarningCode,
    val message: String,
)

@Serializable
enum class BenchmarkWarningCode {
    PROFIT_TRUNCATED_TO_MINOR_UNITS,
}

@Summary("Validation error that blocks a benchmark calculation.")
@Serializable
data class BenchmarkValidationError(
    val code: BenchmarkValidationErrorCode,
    val message: String,
)

@Serializable
enum class BenchmarkValidationErrorCode {
    NON_POSITIVE_INITIAL_INVESTMENT,
    NEGATIVE_ANNUAL_RETURN_RATE,
    NEGATIVE_HOLDING_DAYS,
    UNSUPPORTED_DECIMAL_SCALE,
    ARITHMETIC_OVERFLOW,
}

object FixedIncomeBenchmarkCalculator {

    fun calculate(input: FixedIncomeBenchmarkInput): FixedIncomeBenchmarkResult {
        val errors = validateInput(input)
        if (errors.isNotEmpty()) {
            return FixedIncomeBenchmarkResult.ValidationFailure(errors)
        }

        val warnings = mutableListOf<BenchmarkWarning>()
        val profit = calculateProfit(input, warnings)
            ?: return failure(BenchmarkValidationErrorCode.ARITHMETIC_OVERFLOW)
        val finalValue = add(input.initialInvestment, profit)
            ?: return failure(BenchmarkValidationErrorCode.ARITHMETIC_OVERFLOW)

        return FixedIncomeBenchmarkResult.Success(
            initialInvestment = input.initialInvestment,
            finalValue = finalValue,
            profit = profit,
            annualReturnRate = input.annualReturnRate,
            holdingDays = input.holdingDays,
            assumptions = assumptions(),
            warnings = warnings.distinct(),
        )
    }

    private fun validateInput(input: FixedIncomeBenchmarkInput): List<BenchmarkValidationError> {
        val errors = mutableListOf<BenchmarkValidationError>()

        if (input.initialInvestment.amountMinor <= 0L) {
            errors += error(
                BenchmarkValidationErrorCode.NON_POSITIVE_INITIAL_INVESTMENT,
                "initialInvestment amount must be positive",
            )
        }
        if (input.annualReturnRate.isNegative) {
            errors += error(
                BenchmarkValidationErrorCode.NEGATIVE_ANNUAL_RETURN_RATE,
                "annualReturnRate must not be negative",
            )
        }
        if (input.holdingDays < 0) {
            errors += error(
                BenchmarkValidationErrorCode.NEGATIVE_HOLDING_DAYS,
                "holdingDays must not be negative",
            )
        }
        if (powerOfTen(input.annualReturnRate.scale) == null) {
            errors += error(
                BenchmarkValidationErrorCode.UNSUPPORTED_DECIMAL_SCALE,
                "annualReturnRate scale is too large to calculate safely",
            )
        }

        return errors
    }

    private fun calculateProfit(
        input: FixedIncomeBenchmarkInput,
        warnings: MutableList<BenchmarkWarning>,
    ): Money? {
        if (input.holdingDays == 0 || input.annualReturnRate.isZero) {
            return Money(0L, input.initialInvestment.currency)
        }

        val rateDivisor = powerOfTen(input.annualReturnRate.scale) ?: return null
        val denominator = multiplyMinor(rateDivisor, DAYS_IN_SIMPLE_ANNUAL_BASIS) ?: return null
        val investmentTimesRate = multiplyMinor(
            input.initialInvestment.amountMinor,
            input.annualReturnRate.unscaledValue,
        ) ?: return null
        val numerator = multiplyMinor(investmentTimesRate, input.holdingDays.toLong()) ?: return null
        val profitMinor = numerator / denominator

        if (numerator % denominator != 0L) {
            warnings += warning(
                BenchmarkWarningCode.PROFIT_TRUNCATED_TO_MINOR_UNITS,
                "benchmark profit was truncated to whole currency minor units",
            )
        }

        return Money(profitMinor, input.initialInvestment.currency)
    }

    private fun assumptions(): List<BenchmarkAssumption> {
        return listOf(
            BenchmarkAssumption(
                BenchmarkAssumptionCode.SIMPLE_DAILY_PRORATED_ANNUAL_RETURN,
                "profit uses simple daily prorated annual return: initialInvestment * annualReturnRate * holdingDays / 365",
            ),
            BenchmarkAssumption(
                BenchmarkAssumptionCode.DAYS_IN_YEAR_IS_365,
                "holding period uses a 365-day annual basis",
            ),
            BenchmarkAssumption(
                BenchmarkAssumptionCode.NO_COMPOUNDING,
                "returns are not compounded in this MVP benchmark scenario",
            ),
            BenchmarkAssumption(
                BenchmarkAssumptionCode.TAXES_AND_FEES_EXCLUDED,
                "taxes, fund management fees, and platform fees are not included",
            ),
        )
    }

    private fun add(first: Money, second: Money): Money? {
        if (first.currency != second.currency) return null
        return addMinor(first.amountMinor, second.amountMinor)?.let { Money(it, first.currency) }
    }

    private fun addMinor(first: Long, second: Long): Long? {
        if (second > 0L && first > Long.MAX_VALUE - second) return null
        if (second < 0L && first < Long.MIN_VALUE - second) return null
        return first + second
    }

    private fun multiplyMinor(first: Long, second: Long): Long? {
        if (first == 0L || second == 0L) return 0L
        if (first == Long.MIN_VALUE && second == -1L) return null
        if (second == Long.MIN_VALUE && first == -1L) return null
        val result = first * second
        return if (result / second == first) result else null
    }

    private fun powerOfTen(scale: Int): Long? {
        var value = 1L
        repeat(scale) {
            value = multiplyMinor(value, 10L) ?: return null
        }
        return value
    }

    private fun failure(code: BenchmarkValidationErrorCode): FixedIncomeBenchmarkResult.ValidationFailure {
        return FixedIncomeBenchmarkResult.ValidationFailure(
            errors = listOf(
                error(
                    code,
                    when (code) {
                        BenchmarkValidationErrorCode.UNSUPPORTED_DECIMAL_SCALE ->
                            "annualReturnRate scale is too large to calculate safely"
                        BenchmarkValidationErrorCode.ARITHMETIC_OVERFLOW ->
                            "calculation overflowed supported Long minor-unit arithmetic"
                        BenchmarkValidationErrorCode.NON_POSITIVE_INITIAL_INVESTMENT ->
                            "initialInvestment amount must be positive"
                        BenchmarkValidationErrorCode.NEGATIVE_ANNUAL_RETURN_RATE ->
                            "annualReturnRate must not be negative"
                        BenchmarkValidationErrorCode.NEGATIVE_HOLDING_DAYS ->
                            "holdingDays must not be negative"
                    },
                ),
            ),
        )
    }

    private fun error(
        code: BenchmarkValidationErrorCode,
        message: String,
    ): BenchmarkValidationError = BenchmarkValidationError(code, message)

    private fun warning(
        code: BenchmarkWarningCode,
        message: String,
    ): BenchmarkWarning = BenchmarkWarning(code, message)
}
