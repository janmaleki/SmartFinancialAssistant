package com.gts.smartfinance.common.domain.usecase

import com.gts.smartfinance.common.domain.annotation.Summary
import com.gts.smartfinance.common.domain.calculator.FixedIncomeBenchmarkCalculator
import com.gts.smartfinance.common.domain.calculator.FixedIncomeBenchmarkInput
import com.gts.smartfinance.common.domain.calculator.FixedIncomeBenchmarkResult
import com.gts.smartfinance.common.domain.calculator.GoldTradeCalculationInput
import com.gts.smartfinance.common.domain.calculator.GoldTradeCalculationResult
import com.gts.smartfinance.common.domain.calculator.GoldTradeCalculator
import com.gts.smartfinance.common.domain.calculator.GoldVsBenchmarkCalculatedInput
import com.gts.smartfinance.common.domain.calculator.GoldVsBenchmarkComparisonCalculator
import com.gts.smartfinance.common.domain.calculator.GoldVsBenchmarkComparisonResult
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.InvestmentTransaction
import kotlinx.serialization.Serializable

@Summary("Input for analyzing a realized gold investment against a fixed-income benchmark.")
@Serializable
data class AnalyzeGoldInvestmentInput(
    val buyTransaction: InvestmentTransaction,
    val sellTransaction: InvestmentTransaction,
    val annualBenchmarkReturnRate: DecimalAmount,
    val holdingDays: Int,
)

@Summary("Unified result for realized gold performance, fixed-income benchmark, and their comparison.")
@Serializable
sealed class AnalyzeGoldInvestmentResult {
    @Serializable
    data class Success(
        val gold: GoldTradeCalculationResult.Success,
        val benchmark: FixedIncomeBenchmarkResult.Success,
        val comparison: GoldVsBenchmarkComparisonResult.Success,
    ) : AnalyzeGoldInvestmentResult()

    @Serializable
    data class ValidationFailure(
        val errors: List<AnalyzeGoldInvestmentError>,
    ) : AnalyzeGoldInvestmentResult()
}

@Summary("Use case-level validation error mapped from the underlying calculation step.")
@Serializable
data class AnalyzeGoldInvestmentError(
    val code: AnalyzeGoldInvestmentErrorCode,
    val message: String,
)

@Serializable
enum class AnalyzeGoldInvestmentErrorCode {
    GOLD_CALCULATION_FAILED,
    GOLD_TRADE_NOT_REALIZED,
    BENCHMARK_CALCULATION_FAILED,
    COMPARISON_FAILED,
}

class AnalyzeGoldInvestmentUseCase {

    operator fun invoke(input: AnalyzeGoldInvestmentInput): AnalyzeGoldInvestmentResult {
        return analyze(input)
    }

    fun analyze(input: AnalyzeGoldInvestmentInput): AnalyzeGoldInvestmentResult {
        val goldResult = when (
            val result = GoldTradeCalculator.calculate(
                GoldTradeCalculationInput(
                    buyTransaction = input.buyTransaction,
                    sellTransaction = input.sellTransaction,
                ),
            )
        ) {
            is GoldTradeCalculationResult.Success -> result
            is GoldTradeCalculationResult.ValidationFailure -> {
                return validationFailure(
                    result.errors.map {
                        AnalyzeGoldInvestmentError(
                            code = AnalyzeGoldInvestmentErrorCode.GOLD_CALCULATION_FAILED,
                            message = "gold calculation failed: ${it.code} - ${it.message}",
                        )
                    },
                )
            }
        }

        val allocatedBuyCost = goldResult.allocatedBuyCost
            ?: return validationFailure(
                AnalyzeGoldInvestmentError(
                    code = AnalyzeGoldInvestmentErrorCode.GOLD_TRADE_NOT_REALIZED,
                    message = "gold analysis requires allocated buy cost from a realized sell transaction",
                ),
            )
        if (goldResult.netProfitLoss == null) {
            return validationFailure(
                AnalyzeGoldInvestmentError(
                    code = AnalyzeGoldInvestmentErrorCode.GOLD_TRADE_NOT_REALIZED,
                    message = "gold analysis requires net profit/loss from a realized sell transaction",
                ),
            )
        }

        val benchmarkResult = when (
            val result = FixedIncomeBenchmarkCalculator.calculate(
                FixedIncomeBenchmarkInput(
                    initialInvestment = allocatedBuyCost,
                    annualReturnRate = input.annualBenchmarkReturnRate,
                    holdingDays = input.holdingDays,
                ),
            )
        ) {
            is FixedIncomeBenchmarkResult.Success -> result
            is FixedIncomeBenchmarkResult.ValidationFailure -> {
                return validationFailure(
                    result.errors.map {
                        AnalyzeGoldInvestmentError(
                            code = AnalyzeGoldInvestmentErrorCode.BENCHMARK_CALCULATION_FAILED,
                            message = "benchmark calculation failed: ${it.code} - ${it.message}",
                        )
                    },
                )
            }
        }

        val comparisonResult = when (
            val result = GoldVsBenchmarkComparisonCalculator.calculate(
                GoldVsBenchmarkCalculatedInput(
                    goldResult = goldResult,
                    benchmarkResult = benchmarkResult,
                ),
            )
        ) {
            is GoldVsBenchmarkComparisonResult.Success -> result
            is GoldVsBenchmarkComparisonResult.ValidationFailure -> {
                return validationFailure(
                    result.errors.map {
                        AnalyzeGoldInvestmentError(
                            code = AnalyzeGoldInvestmentErrorCode.COMPARISON_FAILED,
                            message = "comparison failed: ${it.code} - ${it.message}",
                        )
                    },
                )
            }
        }

        return AnalyzeGoldInvestmentResult.Success(
            gold = goldResult,
            benchmark = benchmarkResult,
            comparison = comparisonResult,
        )
    }

    private fun validationFailure(
        error: AnalyzeGoldInvestmentError,
    ): AnalyzeGoldInvestmentResult.ValidationFailure {
        return validationFailure(listOf(error))
    }

    private fun validationFailure(
        errors: List<AnalyzeGoldInvestmentError>,
    ): AnalyzeGoldInvestmentResult.ValidationFailure {
        return AnalyzeGoldInvestmentResult.ValidationFailure(errors)
    }
}
