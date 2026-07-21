package com.gts.smartfinance.common.domain.usecase

import com.gts.smartfinance.common.domain.calculator.ComparisonWinner
import com.gts.smartfinance.common.domain.model.AssetIds
import com.gts.smartfinance.common.domain.model.AssetQuantity
import com.gts.smartfinance.common.domain.model.CurrencyCode
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Fee
import com.gts.smartfinance.common.domain.model.FeeType
import com.gts.smartfinance.common.domain.model.InvestmentTransaction
import com.gts.smartfinance.common.domain.model.InvestmentTransactionType
import com.gts.smartfinance.common.domain.model.Money
import com.gts.smartfinance.common.domain.model.Price
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnalyzeGoldInvestmentUseCaseTest {

    private val useCase = AnalyzeGoldInvestmentUseCase()

    @Test
    fun successfulAnalysisReturnsGoldBenchmarkAndComparison() {
        val result = analyzeSuccess()

        assertEquals(Money(30_000L, CurrencyCode.IRT_OLD), result.gold.netProfitLoss)
        assertEquals(Money(20_000L, CurrencyCode.IRT_OLD), result.benchmark.profit)
        assertEquals(Money(10_000L, CurrencyCode.IRT_OLD), result.comparison.difference)
    }

    @Test
    fun benchmarkInitialInvestmentIsTakenFromGoldAllocatedBuyCost() {
        val result = analyzeSuccess(
            buyTransaction = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(2_000L)),
            ),
            sellTransaction = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                settlementMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(Money(102_000L, CurrencyCode.IRT_OLD), result.gold.allocatedBuyCost)
        assertEquals(Money(102_000L, CurrencyCode.IRT_OLD), result.benchmark.initialInvestment)
    }

    @Test
    fun goldCalculationFailureIsMapped() {
        val result = analyzeFailure(
            buyTransaction = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(1L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
            ),
            sellTransaction = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(AnalyzeGoldInvestmentErrorCode.GOLD_CALCULATION_FAILED, result.errors.single().code)
        assertTrue(result.errors.single().message.contains("SELL_QUANTITY_EXCEEDS_BUY_QUANTITY"))
    }

    @Test
    fun benchmarkCalculationFailureIsMapped() {
        val result = analyzeFailure(
            annualBenchmarkReturnRate = DecimalAmount(unscaledValue = -1L, scale = 2),
        )

        assertEquals(AnalyzeGoldInvestmentErrorCode.BENCHMARK_CALCULATION_FAILED, result.errors.single().code)
        assertTrue(result.errors.single().message.contains("NEGATIVE_ANNUAL_RETURN_RATE"))
    }

    @Test
    fun comparisonFailureIsMapped() {
        val result = analyzeFailure(
            buyTransaction = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(10_000_000_000_000L, CurrencyCode.IRT_OLD),
            ),
            sellTransaction = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                settlementMoney = Money(10_000_000_000_001L, CurrencyCode.IRT_OLD),
            ),
            annualBenchmarkReturnRate = DecimalAmount(unscaledValue = 1L, scale = 0),
            holdingDays = 365,
        )

        assertEquals(AnalyzeGoldInvestmentErrorCode.COMPARISON_FAILED, result.errors.single().code)
        assertTrue(result.errors.single().message.contains("ARITHMETIC_OVERFLOW"))
    }

    @Test
    fun partialSellUsesAllocatedPartialBuyCostAsBenchmarkInitialInvestment() {
        val result = analyzeSuccess(
            buyTransaction = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(2_000L)),
            ),
            sellTransaction = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(1L),
                settlementMoney = Money(70_000L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(Money(51_000L, CurrencyCode.IRT_OLD), result.gold.allocatedBuyCost)
        assertEquals(Money(51_000L, CurrencyCode.IRT_OLD), result.benchmark.initialInvestment)
    }

    @Test
    fun resultWinnerIsExposedThroughComparison() {
        val result = analyzeSuccess()

        assertEquals(ComparisonWinner.GOLD, result.comparison.winner)
    }

    private fun analyzeSuccess(
        buyTransaction: InvestmentTransaction = transaction(
            id = "buy-1",
            transactionType = InvestmentTransactionType.BUY,
            settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
        ),
        sellTransaction: InvestmentTransaction = transaction(
            id = "sell-1",
            transactionType = InvestmentTransactionType.SELL,
            settlementMoney = Money(130_000L, CurrencyCode.IRT_OLD),
        ),
        annualBenchmarkReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 20L, scale = 2),
        holdingDays: Int = 365,
    ): AnalyzeGoldInvestmentResult.Success {
        return when (
            val result = useCase(
                AnalyzeGoldInvestmentInput(
                    buyTransaction = buyTransaction,
                    sellTransaction = sellTransaction,
                    annualBenchmarkReturnRate = annualBenchmarkReturnRate,
                    holdingDays = holdingDays,
                ),
            )
        ) {
            is AnalyzeGoldInvestmentResult.Success -> result
            is AnalyzeGoldInvestmentResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun analyzeFailure(
        buyTransaction: InvestmentTransaction = transaction(
            id = "buy-1",
            transactionType = InvestmentTransactionType.BUY,
            settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
        ),
        sellTransaction: InvestmentTransaction = transaction(
            id = "sell-1",
            transactionType = InvestmentTransactionType.SELL,
            settlementMoney = Money(130_000L, CurrencyCode.IRT_OLD),
        ),
        annualBenchmarkReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 20L, scale = 2),
        holdingDays: Int = 365,
    ): AnalyzeGoldInvestmentResult.ValidationFailure {
        return when (
            val result = useCase.analyze(
                AnalyzeGoldInvestmentInput(
                    buyTransaction = buyTransaction,
                    sellTransaction = sellTransaction,
                    annualBenchmarkReturnRate = annualBenchmarkReturnRate,
                    holdingDays = holdingDays,
                ),
            )
        ) {
            is AnalyzeGoldInvestmentResult.Success -> error("Expected validation failure, got $result")
            is AnalyzeGoldInvestmentResult.ValidationFailure -> result
        }
    }

    private fun transaction(
        id: String,
        transactionType: InvestmentTransactionType,
        quantity: DecimalAmount = DecimalAmount.fromWhole(1L),
        settlementMoney: Money,
        fees: List<Fee> = emptyList(),
    ): InvestmentTransaction {
        return InvestmentTransaction(
            id = id,
            transactionType = transactionType,
            tradedAsset = AssetQuantity(
                amount = quantity,
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            ),
            settlementMoney = settlementMoney,
            unitPrice = Price(
                money = settlementMoney,
                perAsset = AssetQuantity(
                    amount = DecimalAmount.fromWhole(1L),
                    assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
                ),
            ),
            fees = fees,
            platformId = "platform-1",
            executedAtEpochMillis = 1_700_000_000_000L,
        )
    }

    private fun moneyFee(amountMinor: Long): Fee {
        return Fee(
            type = FeeType.MONEY,
            moneyAmount = Money(amountMinor, CurrencyCode.IRT_OLD),
        )
    }
}
