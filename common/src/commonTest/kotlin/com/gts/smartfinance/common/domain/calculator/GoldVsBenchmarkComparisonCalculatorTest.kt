package com.gts.smartfinance.common.domain.calculator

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

class GoldVsBenchmarkComparisonCalculatorTest {

    @Test
    fun goldBeatsBenchmark() {
        val result = calculateSuccess(
            goldSellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            benchmarkRate = DecimalAmount(unscaledValue = 20L, scale = 2),
        )

        assertEquals(Money(30_000L, CurrencyCode.IRT_OLD), result.goldProfitLoss)
        assertEquals(Money(20_000L, CurrencyCode.IRT_OLD), result.benchmarkProfit)
        assertEquals(Money(10_000L, CurrencyCode.IRT_OLD), result.difference)
        assertEquals(ComparisonWinner.GOLD, result.winner)
    }

    @Test
    fun benchmarkBeatsGold() {
        val result = calculateSuccess(
            goldSellMoney = Money(110_000L, CurrencyCode.IRT_OLD),
            benchmarkRate = DecimalAmount(unscaledValue = 20L, scale = 2),
        )

        assertEquals(Money(-10_000L, CurrencyCode.IRT_OLD), result.difference)
        assertEquals(ComparisonWinner.BENCHMARK, result.winner)
    }

    @Test
    fun equalResult() {
        val result = calculateSuccess(
            goldSellMoney = Money(120_000L, CurrencyCode.IRT_OLD),
            benchmarkRate = DecimalAmount(unscaledValue = 20L, scale = 2),
        )

        assertEquals(Money(0L, CurrencyCode.IRT_OLD), result.difference)
        assertEquals(ComparisonWinner.EQUAL, result.winner)
    }

    @Test
    fun resultBasedComparisonSucceedsWhenSuccessfulResultsAreValid() {
        val goldResult = calculateGoldSuccess(goldInput(sellMoney = Money(130_000L, CurrencyCode.IRT_OLD)))
        val benchmarkResult = calculateBenchmarkSuccess(
            benchmarkInput(
                initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
                annualReturnRate = DecimalAmount(unscaledValue = 20L, scale = 2),
            ),
        )

        val result = calculateResultSuccess(goldResult, benchmarkResult)

        assertEquals(Money(30_000L, CurrencyCode.IRT_OLD), result.goldProfitLoss)
        assertEquals(Money(20_000L, CurrencyCode.IRT_OLD), result.benchmarkProfit)
        assertEquals(Money(10_000L, CurrencyCode.IRT_OLD), result.difference)
        assertEquals(ComparisonWinner.GOLD, result.winner)
    }

    @Test
    fun resultBasedComparisonRejectsMissingRealizedGoldProfitLoss() {
        val goldResult = calculateGoldSuccess(
            GoldTradeCalculationInput(
                buyTransaction = transaction(
                    id = "buy-1",
                    transactionType = InvestmentTransactionType.BUY,
                    settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                ),
            ),
        )
        val benchmarkResult = calculateBenchmarkSuccess()

        val result = calculateResultFailure(goldResult, benchmarkResult)

        assertEquals(ComparisonValidationErrorCode.GOLD_TRADE_NOT_REALIZED, result.errors.single().code)
    }

    @Test
    fun resultBasedComparisonRejectsBenchmarkInitialInvestmentMismatch() {
        val goldResult = calculateGoldSuccess()
        val benchmarkResult = calculateBenchmarkSuccess(
            benchmarkInput(initialInvestment = Money(99_999L, CurrencyCode.IRT_OLD)),
        )

        val result = calculateResultFailure(goldResult, benchmarkResult)

        assertEquals(
            ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
            result.errors.single().code,
        )
    }

    @Test
    fun inputBasedComparisonStillWorks() {
        val result = calculateSuccess()

        assertEquals(Money(30_000L, CurrencyCode.IRT_OLD), result.goldProfitLoss)
        assertEquals(Money(20_000L, CurrencyCode.IRT_OLD), result.benchmarkProfit)
        assertEquals(Money(10_000L, CurrencyCode.IRT_OLD), result.difference)
    }

    @Test
    fun goldTradeWithoutSellIsRejected() {
        val result = calculateFailure(
            goldTradeInput = GoldTradeCalculationInput(
                buyTransaction = transaction(
                    id = "buy-1",
                    transactionType = InvestmentTransactionType.BUY,
                    settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                ),
            ),
        )

        assertEquals(ComparisonValidationErrorCode.GOLD_TRADE_NOT_REALIZED, result.errors.single().code)
    }

    @Test
    fun goldCalculatorValidationFailureIsMapped() {
        val result = calculateFailure(
            goldTradeInput = goldInput(
                buyQuantity = DecimalAmount.fromWhole(1L),
                sellQuantity = DecimalAmount.fromWhole(2L),
            ),
        )

        assertEquals(ComparisonValidationErrorCode.GOLD_CALCULATION_FAILED, result.errors.single().code)
        assertTrue(result.errors.single().message.contains("SELL_QUANTITY_EXCEEDS_BUY_QUANTITY"))
    }

    @Test
    fun benchmarkCalculatorValidationFailureIsMapped() {
        val result = calculateFailure(
            benchmarkInput = benchmarkInput(
                annualReturnRate = DecimalAmount(unscaledValue = -1L, scale = 2),
            ),
        )

        assertEquals(ComparisonValidationErrorCode.BENCHMARK_CALCULATION_FAILED, result.errors.single().code)
        assertTrue(result.errors.single().message.contains("NEGATIVE_ANNUAL_RETURN_RATE"))
    }

    @Test
    fun currencyMismatchBetweenGoldAndBenchmarkIsRejected() {
        val result = calculateFailure(
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(100_000L, CurrencyCode.USD),
            ),
        )

        assertEquals(
            ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
            result.errors.single().code,
        )
    }

    @Test
    fun benchmarkInitialInvestmentEqualToGoldAllocatedBuyCostSucceeds() {
        val result = calculateSuccess(
            goldTradeInput = goldInput(
                buyMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                sellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            ),
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
                annualReturnRate = DecimalAmount(unscaledValue = 20L, scale = 2),
            ),
        )

        assertEquals(Money(100_000L, CurrencyCode.IRT_OLD), result.goldResult.allocatedBuyCost)
        assertEquals(Money(100_000L, CurrencyCode.IRT_OLD), result.benchmarkResult.initialInvestment)
    }

    @Test
    fun benchmarkInitialInvestmentWithDifferentAmountIsRejected() {
        val result = calculateFailure(
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(99_999L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(
            ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
            result.errors.single().code,
        )
    }

    @Test
    fun benchmarkInitialInvestmentWithDifferentCurrencyIsRejected() {
        val result = calculateFailure(
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(100_000L, CurrencyCode.USD),
            ),
        )

        assertEquals(
            ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
            result.errors.single().code,
        )
    }

    @Test
    fun partialSellComparisonRequiresBenchmarkInitialInvestmentEqualToAllocatedPartialBuyCost() {
        val partialGoldInput = goldInput(
            buyMoney = Money(100_000L, CurrencyCode.IRT_OLD),
            sellMoney = Money(70_000L, CurrencyCode.IRT_OLD),
            buyQuantity = DecimalAmount.fromWhole(2L),
            sellQuantity = DecimalAmount.fromWhole(1L),
            buyFees = listOf(moneyFee(2_000L)),
        )

        val success = calculateSuccess(
            goldTradeInput = partialGoldInput,
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(51_000L, CurrencyCode.IRT_OLD),
                annualReturnRate = DecimalAmount(unscaledValue = 20L, scale = 2),
            ),
        )
        val failure = calculateFailure(
            goldTradeInput = partialGoldInput,
            benchmarkInput = benchmarkInput(
                initialInvestment = Money(100_000L, CurrencyCode.IRT_OLD),
                annualReturnRate = DecimalAmount(unscaledValue = 20L, scale = 2),
            ),
        )

        assertEquals(Money(51_000L, CurrencyCode.IRT_OLD), success.goldResult.allocatedBuyCost)
        assertEquals(Money(51_000L, CurrencyCode.IRT_OLD), success.benchmarkResult.initialInvestment)
        assertEquals(
            ComparisonValidationErrorCode.BENCHMARK_INITIAL_INVESTMENT_MISMATCH,
            failure.errors.single().code,
        )
    }

    @Test
    fun differenceIsCalculatedCorrectly() {
        val result = calculateSuccess(
            goldSellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            benchmarkRate = DecimalAmount(unscaledValue = 20L, scale = 2),
        )

        assertEquals(Money(10_000L, CurrencyCode.IRT_OLD), result.difference)
    }

    @Test
    fun returnRateDifferenceIsCalculatedCorrectly() {
        val result = calculateSuccess(
            goldSellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
            benchmarkRate = DecimalAmount(unscaledValue = 20L, scale = 2),
        )

        assertEquals(DecimalAmount(unscaledValue = 300_000L, scale = 6), result.goldReturnRate)
        assertEquals(DecimalAmount(unscaledValue = 200_000L, scale = 6), result.benchmarkReturnRate)
        assertEquals(DecimalAmount(unscaledValue = 100_000L, scale = 6), result.returnRateDifference)
    }

    @Test
    fun warningsAndAssumptionsAreExposed() {
        val result = calculateSuccess(
            goldTradeInput = goldInput(
                sellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
                buyFees = listOf(assetQuantityFee()),
            ),
            benchmarkInput = benchmarkInput(
                annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
                holdingDays = 1,
            ),
        )

        assertTrue(
            result.warnings.any {
                it.code == ComparisonWarningCode.GOLD_CALCULATOR_WARNING &&
                    it.message.contains("ASSET_QUANTITY_FEE_REPORTED_SEPARATELY")
            },
        )
        assertTrue(
            result.warnings.any {
                it.code == ComparisonWarningCode.BENCHMARK_CALCULATOR_WARNING &&
                    it.message.contains("PROFIT_TRUNCATED_TO_MINOR_UNITS")
            },
        )
        assertTrue(
            result.assumptions.any {
                it.code == ComparisonAssumptionCode.REALIZED_GOLD_PROFIT_LOSS
            },
        )
        assertTrue(
            result.assumptions.any {
                it.code == ComparisonAssumptionCode.GOLD_CALCULATOR_ASSUMPTION
            },
        )
        assertTrue(
            result.assumptions.any {
                it.code == ComparisonAssumptionCode.BENCHMARK_CALCULATOR_ASSUMPTION
            },
        )
    }

    @Test
    fun resultBasedWarningsAndAssumptionsArePreserved() {
        val goldResult = calculateGoldSuccess(
            goldInput(
                sellMoney = Money(130_000L, CurrencyCode.IRT_OLD),
                buyFees = listOf(assetQuantityFee()),
            ),
        )
        val benchmarkResult = calculateBenchmarkSuccess(
            benchmarkInput(
                annualReturnRate = DecimalAmount(unscaledValue = 30L, scale = 2),
                holdingDays = 1,
            ),
        )
        val result = calculateResultSuccess(goldResult, benchmarkResult)

        assertTrue(
            result.warnings.any {
                it.code == ComparisonWarningCode.GOLD_CALCULATOR_WARNING &&
                    it.message.contains("ASSET_QUANTITY_FEE_REPORTED_SEPARATELY")
            },
        )
        assertTrue(
            result.warnings.any {
                it.code == ComparisonWarningCode.BENCHMARK_CALCULATOR_WARNING &&
                    it.message.contains("PROFIT_TRUNCATED_TO_MINOR_UNITS")
            },
        )
        assertTrue(
            result.assumptions.any {
                it.code == ComparisonAssumptionCode.GOLD_CALCULATOR_ASSUMPTION
            },
        )
        assertTrue(
            result.assumptions.any {
                it.code == ComparisonAssumptionCode.BENCHMARK_CALCULATOR_ASSUMPTION
            },
        )
    }

    private fun calculateSuccess(
        goldSellMoney: Money = Money(130_000L, CurrencyCode.IRT_OLD),
        benchmarkRate: DecimalAmount = DecimalAmount(unscaledValue = 20L, scale = 2),
        goldTradeInput: GoldTradeCalculationInput = goldInput(sellMoney = goldSellMoney),
        benchmarkInput: FixedIncomeBenchmarkInput = benchmarkInput(annualReturnRate = benchmarkRate),
    ): GoldVsBenchmarkComparisonResult.Success {
        return when (
            val result = GoldVsBenchmarkComparisonCalculator.calculate(
                GoldVsBenchmarkComparisonInput(
                    goldTradeInput = goldTradeInput,
                    benchmarkInput = benchmarkInput,
                ),
            )
        ) {
            is GoldVsBenchmarkComparisonResult.Success -> result
            is GoldVsBenchmarkComparisonResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun calculateFailure(
        goldTradeInput: GoldTradeCalculationInput = goldInput(),
        benchmarkInput: FixedIncomeBenchmarkInput = benchmarkInput(),
    ): GoldVsBenchmarkComparisonResult.ValidationFailure {
        return when (
            val result = GoldVsBenchmarkComparisonCalculator.calculate(
                GoldVsBenchmarkComparisonInput(
                    goldTradeInput = goldTradeInput,
                    benchmarkInput = benchmarkInput,
                ),
            )
        ) {
            is GoldVsBenchmarkComparisonResult.Success -> error("Expected validation failure, got $result")
            is GoldVsBenchmarkComparisonResult.ValidationFailure -> result
        }
    }

    private fun calculateResultSuccess(
        goldResult: GoldTradeCalculationResult.Success = calculateGoldSuccess(),
        benchmarkResult: FixedIncomeBenchmarkResult.Success = calculateBenchmarkSuccess(),
    ): GoldVsBenchmarkComparisonResult.Success {
        return when (
            val result = GoldVsBenchmarkComparisonCalculator.calculate(
                GoldVsBenchmarkCalculatedInput(
                    goldResult = goldResult,
                    benchmarkResult = benchmarkResult,
                ),
            )
        ) {
            is GoldVsBenchmarkComparisonResult.Success -> result
            is GoldVsBenchmarkComparisonResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun calculateResultFailure(
        goldResult: GoldTradeCalculationResult.Success = calculateGoldSuccess(),
        benchmarkResult: FixedIncomeBenchmarkResult.Success = calculateBenchmarkSuccess(),
    ): GoldVsBenchmarkComparisonResult.ValidationFailure {
        return when (
            val result = GoldVsBenchmarkComparisonCalculator.calculate(
                GoldVsBenchmarkCalculatedInput(
                    goldResult = goldResult,
                    benchmarkResult = benchmarkResult,
                ),
            )
        ) {
            is GoldVsBenchmarkComparisonResult.Success -> error("Expected validation failure, got $result")
            is GoldVsBenchmarkComparisonResult.ValidationFailure -> result
        }
    }

    private fun calculateGoldSuccess(
        goldTradeInput: GoldTradeCalculationInput = goldInput(),
    ): GoldTradeCalculationResult.Success {
        return when (val result = GoldTradeCalculator.calculate(goldTradeInput)) {
            is GoldTradeCalculationResult.Success -> result
            is GoldTradeCalculationResult.ValidationFailure -> error("Expected gold success, got ${result.errors}")
        }
    }

    private fun calculateBenchmarkSuccess(
        benchmarkInput: FixedIncomeBenchmarkInput = benchmarkInput(),
    ): FixedIncomeBenchmarkResult.Success {
        return when (val result = FixedIncomeBenchmarkCalculator.calculate(benchmarkInput)) {
            is FixedIncomeBenchmarkResult.Success -> result
            is FixedIncomeBenchmarkResult.ValidationFailure ->
                error("Expected benchmark success, got ${result.errors}")
        }
    }

    private fun goldInput(
        buyMoney: Money = Money(100_000L, CurrencyCode.IRT_OLD),
        sellMoney: Money = Money(130_000L, CurrencyCode.IRT_OLD),
        buyQuantity: DecimalAmount = DecimalAmount.fromWhole(1L),
        sellQuantity: DecimalAmount = DecimalAmount.fromWhole(1L),
        buyFees: List<Fee> = emptyList(),
    ): GoldTradeCalculationInput {
        return GoldTradeCalculationInput(
            buyTransaction = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = buyQuantity,
                settlementMoney = buyMoney,
                fees = buyFees,
            ),
            sellTransaction = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = sellQuantity,
                settlementMoney = sellMoney,
            ),
        )
    }

    private fun benchmarkInput(
        initialInvestment: Money = Money(100_000L, CurrencyCode.IRT_OLD),
        annualReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 20L, scale = 2),
        holdingDays: Int = 365,
    ): FixedIncomeBenchmarkInput {
        return FixedIncomeBenchmarkInput(
            initialInvestment = initialInvestment,
            annualReturnRate = annualReturnRate,
            holdingDays = holdingDays,
        )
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

    private fun assetQuantityFee(): Fee {
        return Fee(
            type = FeeType.ASSET_QUANTITY,
            chargedAssetQuantity = AssetQuantity(
                amount = DecimalAmount(unscaledValue = 5L, scale = 3),
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            ),
        )
    }

    private fun moneyFee(amountMinor: Long): Fee {
        return Fee(
            type = FeeType.MONEY,
            moneyAmount = Money(amountMinor, CurrencyCode.IRT_OLD),
        )
    }
}
