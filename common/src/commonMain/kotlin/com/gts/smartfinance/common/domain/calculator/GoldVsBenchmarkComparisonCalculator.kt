package com.gts.smartfinance.common.domain.calculator

import com.gts.smartfinance.common.domain.annotation.Summary
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Money
import kotlinx.serialization.Serializable

private const val COMPARISON_RATE_SCALE = 6

/**
 * Compares a completed gold trade with a fixed-income benchmark scenario.
 *
 * The benchmark initial investment must equal the realized gold allocated buy cost, including
 * proportional cost basis for partial sells, so both scenarios use the same realized capital.
 */
@Summary("Input for comparing a completed gold trade with a fixed-income benchmark scenario using the same realized capital.")
@Serializable
data class GoldVsBenchmarkComparisonInput(
    val goldTradeInput: GoldTradeCalculationInput,
    val benchmarkInput: FixedIncomeBenchmarkInput,
)

@Summary("Input for comparing already calculated successful gold and benchmark results.")
@Serializable
data class GoldVsBenchmarkCalculatedInput(
    val goldResult: GoldTradeCalculationResult.Success,
    val benchmarkResult: FixedIncomeBenchmarkResult.Success,
)

@Summary("Calculator result for comparing gold performance with a fixed-income benchmark.")
@Serializable
sealed class GoldVsBenchmarkComparisonResult {
    @Summary("Successful comparison between realized gold profit/loss and benchmark profit.")
    @Serializable
    data class Success(
        val goldResult: GoldTradeCalculationResult.Success,
        val benchmarkResult: FixedIncomeBenchmarkResult.Success,
        val goldProfitLoss: Money,
        val benchmarkProfit: Money,
        val difference: Money,
        val winner: ComparisonWinner,
        val goldReturnRate: DecimalAmount?,
        val benchmarkReturnRate: DecimalAmount?,
        val returnRateDifference: DecimalAmount?,
        val assumptions: List<ComparisonAssumption>,
        val warnings: List<ComparisonWarning>,
    ) : GoldVsBenchmarkComparisonResult()

    @Summary("Validation failure that prevents a deterministic comparison.")
    @Serializable
    data class ValidationFailure(
        val errors: List<ComparisonValidationError>,
    ) : GoldVsBenchmarkComparisonResult()
}

@Serializable
enum class ComparisonWinner {
    GOLD,
    BENCHMARK,
    EQUAL,
}

@Summary("Documented assumption used by the comparison calculator.")
@Serializable
data class ComparisonAssumption(
    val code: ComparisonAssumptionCode,
    val message: String,
)

@Serializable
enum class ComparisonAssumptionCode {
    REALIZED_GOLD_PROFIT_LOSS,
    BENCHMARK_SIMPLE_DAILY_PRORATED_RETURN,
    NO_CURRENCY_CONVERSION,
    TAXES_AND_EXTERNAL_COSTS_EXCLUDED_UNLESS_IN_FEES,
    GOLD_CALCULATOR_ASSUMPTION,
    BENCHMARK_CALCULATOR_ASSUMPTION,
}

@Summary("Non-fatal comparison warning.")
@Serializable
data class ComparisonWarning(
    val code: ComparisonWarningCode,
    val message: String,
)

@Serializable
enum class ComparisonWarningCode {
    GOLD_CALCULATOR_WARNING,
    BENCHMARK_CALCULATOR_WARNING,
    BENCHMARK_RETURN_RATE_TRUNCATED,
    RETURN_RATE_DIFFERENCE_UNAVAILABLE,
}

@Summary("Validation error that blocks a gold versus benchmark comparison.")
@Serializable
data class ComparisonValidationError(
    val code: ComparisonValidationErrorCode,
    val message: String,
)

@Serializable
enum class ComparisonValidationErrorCode {
    GOLD_CALCULATION_FAILED,
    BENCHMARK_CALCULATION_FAILED,
    GOLD_TRADE_NOT_REALIZED,
    BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
    CURRENCY_MISMATCH,
    UNSUPPORTED_DECIMAL_SCALE,
    ARITHMETIC_OVERFLOW,
}

object GoldVsBenchmarkComparisonCalculator {

    fun calculate(input: GoldVsBenchmarkComparisonInput): GoldVsBenchmarkComparisonResult {
        val goldResult = when (val result = GoldTradeCalculator.calculate(input.goldTradeInput)) {
            is GoldTradeCalculationResult.Success -> result
            is GoldTradeCalculationResult.ValidationFailure -> {
                return failure(
                    result.errors.map {
                        error(
                            ComparisonValidationErrorCode.GOLD_CALCULATION_FAILED,
                            "gold calculation failed: ${it.code} - ${it.message}",
                        )
                    },
                )
            }
        }
        val benchmarkResult = when (val result = FixedIncomeBenchmarkCalculator.calculate(input.benchmarkInput)) {
            is FixedIncomeBenchmarkResult.Success -> result
            is FixedIncomeBenchmarkResult.ValidationFailure -> {
                return failure(
                    result.errors.map {
                        error(
                            ComparisonValidationErrorCode.BENCHMARK_CALCULATION_FAILED,
                            "benchmark calculation failed: ${it.code} - ${it.message}",
                        )
                    },
                )
            }
        }

        return calculate(
            GoldVsBenchmarkCalculatedInput(
                goldResult = goldResult,
                benchmarkResult = benchmarkResult,
            ),
        )
    }

    fun calculate(input: GoldVsBenchmarkCalculatedInput): GoldVsBenchmarkComparisonResult {
        val goldResult = input.goldResult
        val benchmarkResult = input.benchmarkResult
        val goldProfitLoss = goldResult.netProfitLoss
            ?: return failure(
                ComparisonValidationErrorCode.GOLD_TRADE_NOT_REALIZED,
                "gold comparison requires a completed trade with a sell transaction",
            )
        val allocatedBuyCost = goldResult.allocatedBuyCost
            ?: return failure(
                ComparisonValidationErrorCode.GOLD_TRADE_NOT_REALIZED,
                "gold comparison requires allocated buy cost from a completed sell transaction",
            )
        validateBenchmarkInitialInvestment(
            benchmarkInitialInvestment = benchmarkResult.initialInvestment,
            allocatedBuyCost = allocatedBuyCost,
        )?.let {
            return it
        }
        val benchmarkProfit = benchmarkResult.profit
        if (goldProfitLoss.currency != benchmarkProfit.currency) {
            return failure(
                ComparisonValidationErrorCode.CURRENCY_MISMATCH,
                "gold profit/loss currency must match benchmark profit currency",
            )
        }

        val difference = subtract(goldProfitLoss, benchmarkProfit)
            ?: return failure(ComparisonValidationErrorCode.ARITHMETIC_OVERFLOW)
        val warnings = comparisonWarnings(goldResult, benchmarkResult).toMutableList()
        val benchmarkReturnRate = calculateBenchmarkReturnRate(benchmarkResult, warnings)
            ?: return failure(ComparisonValidationErrorCode.ARITHMETIC_OVERFLOW)
        val returnRateDifference = if (goldResult.returnRate != null) {
            subtractDecimal(goldResult.returnRate, benchmarkReturnRate)
                ?: return failure(ComparisonValidationErrorCode.ARITHMETIC_OVERFLOW)
        } else {
            warnings += warning(
                ComparisonWarningCode.RETURN_RATE_DIFFERENCE_UNAVAILABLE,
                "return rate difference is unavailable because gold return rate is unavailable",
            )
            null
        }

        return GoldVsBenchmarkComparisonResult.Success(
            goldResult = goldResult,
            benchmarkResult = benchmarkResult,
            goldProfitLoss = goldProfitLoss,
            benchmarkProfit = benchmarkProfit,
            difference = difference,
            winner = winner(difference),
            goldReturnRate = goldResult.returnRate,
            benchmarkReturnRate = benchmarkReturnRate,
            returnRateDifference = returnRateDifference,
            assumptions = comparisonAssumptions(goldResult, benchmarkResult),
            warnings = warnings.distinct(),
        )
    }

    private fun validateBenchmarkInitialInvestment(
        benchmarkInitialInvestment: Money,
        allocatedBuyCost: Money,
    ): GoldVsBenchmarkComparisonResult.ValidationFailure? {
        if (
            benchmarkInitialInvestment.currency != allocatedBuyCost.currency ||
            benchmarkInitialInvestment.amountMinor != allocatedBuyCost.amountMinor
        ) {
            return failure(
                ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
                "benchmark initial investment must equal gold allocated buy cost",
            )
        }
        return null
    }

    private fun calculateBenchmarkReturnRate(
        benchmarkResult: FixedIncomeBenchmarkResult.Success,
        warnings: MutableList<ComparisonWarning>,
    ): DecimalAmount? {
        val initialMinor = benchmarkResult.initialInvestment.amountMinor
        if (initialMinor <= 0L) return null
        val scaleFactor = powerOfTen(COMPARISON_RATE_SCALE) ?: return null
        val numerator = multiplyMinor(benchmarkResult.profit.amountMinor, scaleFactor) ?: return null
        val unscaledRate = numerator / initialMinor
        if (numerator % initialMinor != 0L) {
            warnings += warning(
                ComparisonWarningCode.BENCHMARK_RETURN_RATE_TRUNCATED,
                "benchmark return rate was truncated to the configured decimal scale",
            )
        }
        return DecimalAmount(unscaledRate, COMPARISON_RATE_SCALE)
    }

    private fun subtractDecimal(first: DecimalAmount, second: DecimalAmount): DecimalAmount? {
        val targetScale = maxOf(first.scale, second.scale)
        val firstUnscaled = scaleDecimal(first, targetScale) ?: return null
        val secondUnscaled = scaleDecimal(second, targetScale) ?: return null
        return subtractMinor(firstUnscaled, secondUnscaled)?.let {
            DecimalAmount(it, targetScale)
        }
    }

    private fun scaleDecimal(value: DecimalAmount, targetScale: Int): Long? {
        if (value.scale == targetScale) return value.unscaledValue
        val scaleDifference = targetScale - value.scale
        if (scaleDifference < 0) return null
        val scaleFactor = powerOfTen(scaleDifference) ?: return null
        return multiplyMinor(value.unscaledValue, scaleFactor)
    }

    private fun comparisonAssumptions(
        goldResult: GoldTradeCalculationResult.Success,
        benchmarkResult: FixedIncomeBenchmarkResult.Success,
    ): List<ComparisonAssumption> {
        return buildList {
            add(
                ComparisonAssumption(
                    ComparisonAssumptionCode.REALIZED_GOLD_PROFIT_LOSS,
                    "comparison uses realized gold profit/loss from a completed buy and sell trade",
                ),
            )
            add(
                ComparisonAssumption(
                    ComparisonAssumptionCode.BENCHMARK_SIMPLE_DAILY_PRORATED_RETURN,
                    "benchmark uses simple daily prorated annual return from the benchmark calculator",
                ),
            )
            add(
                ComparisonAssumption(
                    ComparisonAssumptionCode.NO_CURRENCY_CONVERSION,
                    "comparison requires matching currencies and does not convert money values",
                ),
            )
            add(
                ComparisonAssumption(
                    ComparisonAssumptionCode.TAXES_AND_EXTERNAL_COSTS_EXCLUDED_UNLESS_IN_FEES,
                    "taxes and external costs are excluded unless they are already represented as transaction fees",
                ),
            )
            goldResult.assumptions.forEach {
                add(
                    ComparisonAssumption(
                        ComparisonAssumptionCode.GOLD_CALCULATOR_ASSUMPTION,
                        "gold assumption ${it.code}: ${it.message}",
                    ),
                )
            }
            benchmarkResult.assumptions.forEach {
                add(
                    ComparisonAssumption(
                        ComparisonAssumptionCode.BENCHMARK_CALCULATOR_ASSUMPTION,
                        "benchmark assumption ${it.code}: ${it.message}",
                    ),
                )
            }
        }.distinct()
    }

    private fun comparisonWarnings(
        goldResult: GoldTradeCalculationResult.Success,
        benchmarkResult: FixedIncomeBenchmarkResult.Success,
    ): List<ComparisonWarning> {
        return buildList {
            goldResult.warnings.forEach {
                add(
                    ComparisonWarning(
                        ComparisonWarningCode.GOLD_CALCULATOR_WARNING,
                        "gold warning ${it.code}: ${it.message}",
                    ),
                )
            }
            benchmarkResult.warnings.forEach {
                add(
                    ComparisonWarning(
                        ComparisonWarningCode.BENCHMARK_CALCULATOR_WARNING,
                        "benchmark warning ${it.code}: ${it.message}",
                    ),
                )
            }
        }
    }

    private fun winner(difference: Money): ComparisonWinner {
        return when {
            difference.amountMinor > 0L -> ComparisonWinner.GOLD
            difference.amountMinor < 0L -> ComparisonWinner.BENCHMARK
            else -> ComparisonWinner.EQUAL
        }
    }

    private fun subtract(first: Money, second: Money): Money? {
        if (first.currency != second.currency) return null
        if (second.amountMinor == Long.MIN_VALUE) return null
        return addMinor(first.amountMinor, -second.amountMinor)?.let { Money(it, first.currency) }
    }

    private fun addMinor(first: Long, second: Long): Long? {
        if (second > 0L && first > Long.MAX_VALUE - second) return null
        if (second < 0L && first < Long.MIN_VALUE - second) return null
        return first + second
    }

    private fun subtractMinor(first: Long, second: Long): Long? {
        if (second == Long.MIN_VALUE) return null
        return addMinor(first, -second)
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

    private fun failure(code: ComparisonValidationErrorCode): GoldVsBenchmarkComparisonResult.ValidationFailure {
        return failure(
            code,
            when (code) {
                ComparisonValidationErrorCode.GOLD_CALCULATION_FAILED -> "gold calculation failed"
                ComparisonValidationErrorCode.BENCHMARK_CALCULATION_FAILED -> "benchmark calculation failed"
                ComparisonValidationErrorCode.GOLD_TRADE_NOT_REALIZED ->
                    "gold comparison requires a completed trade with a sell transaction"
                ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH ->
                    "benchmark initial investment must equal gold allocated buy cost"
                ComparisonValidationErrorCode.CURRENCY_MISMATCH ->
                    "gold profit/loss currency must match benchmark profit currency"
                ComparisonValidationErrorCode.UNSUPPORTED_DECIMAL_SCALE ->
                    "decimal scale is too large to calculate safely"
                ComparisonValidationErrorCode.ARITHMETIC_OVERFLOW ->
                    "calculation overflowed supported Long minor-unit arithmetic"
            },
        )
    }

    private fun failure(
        code: ComparisonValidationErrorCode,
        message: String,
    ): GoldVsBenchmarkComparisonResult.ValidationFailure {
        return failure(listOf(error(code, message)))
    }

    private fun failure(errors: List<ComparisonValidationError>): GoldVsBenchmarkComparisonResult.ValidationFailure {
        return GoldVsBenchmarkComparisonResult.ValidationFailure(errors)
    }

    private fun error(
        code: ComparisonValidationErrorCode,
        message: String,
    ): ComparisonValidationError = ComparisonValidationError(code, message)

    private fun warning(
        code: ComparisonWarningCode,
        message: String,
    ): ComparisonWarning = ComparisonWarning(code, message)
}
