package com.gts.smartfinance.common.presentation

import com.gts.smartfinance.common.domain.calculator.ComparisonWinner
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Money
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentResult
import kotlinx.serialization.Serializable

@Serializable
data class GoldInvestmentAnalysisPresentation(
    val status: GoldInvestmentAnalysisStatus,
    val title: String,
    val summaryMessage: String,
    val goldProfitLossText: String?,
    val benchmarkProfitText: String?,
    val differenceText: String?,
    val winnerText: String?,
    val goldReturnRateText: String?,
    val benchmarkReturnRateText: String?,
    val returnRateDifferenceText: String?,
    val warningMessages: List<String>,
    val assumptionMessages: List<String>,
    val errorMessages: List<String>,
)

@Serializable
enum class GoldInvestmentAnalysisStatus {
    SUCCESS,
    FAILURE,
}

class GoldInvestmentAnalysisPresentationMapper {

    fun map(result: AnalyzeGoldInvestmentResult): GoldInvestmentAnalysisPresentation {
        return when (result) {
            is AnalyzeGoldInvestmentResult.Success -> mapSuccess(result)
            is AnalyzeGoldInvestmentResult.ValidationFailure -> mapFailure(result)
        }
    }

    private fun mapSuccess(
        result: AnalyzeGoldInvestmentResult.Success,
    ): GoldInvestmentAnalysisPresentation {
        val comparison = result.comparison
        return GoldInvestmentAnalysisPresentation(
            status = GoldInvestmentAnalysisStatus.SUCCESS,
            title = "Gold investment analysis",
            summaryMessage = summaryMessage(comparison.winner),
            goldProfitLossText = result.gold.netProfitLoss?.let(::formatMoney),
            benchmarkProfitText = formatMoney(result.benchmark.profit),
            differenceText = formatMoney(comparison.difference),
            winnerText = winnerText(comparison.winner),
            goldReturnRateText = comparison.goldReturnRate?.let(::formatPercent),
            benchmarkReturnRateText = comparison.benchmarkReturnRate?.let(::formatPercent),
            returnRateDifferenceText = comparison.returnRateDifference?.let(::formatPercent),
            warningMessages = comparison.warnings.map { it.message },
            assumptionMessages = comparison.assumptions.map { it.message },
            errorMessages = emptyList(),
        )
    }

    private fun mapFailure(
        result: AnalyzeGoldInvestmentResult.ValidationFailure,
    ): GoldInvestmentAnalysisPresentation {
        return GoldInvestmentAnalysisPresentation(
            status = GoldInvestmentAnalysisStatus.FAILURE,
            title = "Analysis could not be completed",
            summaryMessage = "Please review the analysis inputs and try again.",
            goldProfitLossText = null,
            benchmarkProfitText = null,
            differenceText = null,
            winnerText = null,
            goldReturnRateText = null,
            benchmarkReturnRateText = null,
            returnRateDifferenceText = null,
            warningMessages = emptyList(),
            assumptionMessages = emptyList(),
            errorMessages = result.errors.map { it.message },
        )
    }

    private fun winnerText(winner: ComparisonWinner): String {
        return when (winner) {
            ComparisonWinner.GOLD -> "Gold performed better than the benchmark"
            ComparisonWinner.BENCHMARK -> "The benchmark performed better than gold"
            ComparisonWinner.EQUAL -> "Gold and benchmark performed equally"
        }
    }

    private fun summaryMessage(winner: ComparisonWinner): String {
        return when (winner) {
            ComparisonWinner.GOLD -> "Gold outperformed the fixed-income benchmark."
            ComparisonWinner.BENCHMARK -> "The fixed-income benchmark outperformed gold."
            ComparisonWinner.EQUAL -> "Gold and the fixed-income benchmark performed equally."
        }
    }

    private fun formatMoney(money: Money): String {
        return "${formatGroupedLong(money.amountMinor)} ${money.currency.name}"
    }

    private fun formatPercent(rate: DecimalAmount): String {
        val hundredthsPercent = dividePowerOfTen(
            digits = absoluteDigits(rate.unscaledValue) + "0000",
            scale = rate.scale,
        )
        val normalized = hundredthsPercent.trimStart('0').ifEmpty { "0" }
        val wholePart = if (normalized.length <= 2) {
            "0"
        } else {
            normalized.dropLast(2)
        }
        val fractionalPart = normalized.takeLast(2).padStart(2, '0')
        val sign = if (rate.unscaledValue < 0L && normalized != "0") "-" else ""
        return "$sign$wholePart.$fractionalPart%"
    }

    private fun dividePowerOfTen(digits: String, scale: Int): String {
        if (scale == 0) return digits
        if (scale >= digits.length) return "0"
        return digits.dropLast(scale)
    }

    private fun formatGroupedLong(value: Long): String {
        val sign = if (value < 0L) "-" else ""
        val digits = absoluteDigits(value)
        val reversedGroups = digits.reversed().chunked(3)
        return sign + reversedGroups.joinToString(",").reversed()
    }

    private fun absoluteDigits(value: Long): String {
        return if (value == Long.MIN_VALUE) {
            "9223372036854775808"
        } else if (value < 0L) {
            (-value).toString()
        } else {
            value.toString()
        }
    }
}
