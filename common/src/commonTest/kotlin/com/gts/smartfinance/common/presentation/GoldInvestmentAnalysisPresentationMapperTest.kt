package com.gts.smartfinance.common.presentation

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
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentError
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentErrorCode
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentInput
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentResult
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoldInvestmentAnalysisPresentationMapperTest {

    private val mapper = GoldInvestmentAnalysisPresentationMapper()
    private val useCase = AnalyzeGoldInvestmentUseCase()

    @Test
    fun successMapsAllMajorMoneyFields() {
        val presentation = mapSuccess()

        assertEquals(GoldInvestmentAnalysisStatus.SUCCESS, presentation.status)
        assertEquals("30,000 IRT_OLD", presentation.goldProfitLossText)
        assertEquals("20,000 IRT_OLD", presentation.benchmarkProfitText)
        assertEquals("10,000 IRT_OLD", presentation.differenceText)
    }

    @Test
    fun successMapsReturnRatesAsPercentDisplayText() {
        val presentation = mapSuccess()

        assertEquals("30.00%", presentation.goldReturnRateText)
        assertEquals("20.00%", presentation.benchmarkReturnRateText)
        assertEquals("10.00%", presentation.returnRateDifferenceText)
    }

    @Test
    fun winnerGoldMapsCorrectTitleSummaryAndWinnerText() {
        val presentation = mapSuccess()

        assertEquals("Gold investment analysis", presentation.title)
        assertEquals("Gold outperformed the fixed-income benchmark.", presentation.summaryMessage)
        assertEquals("Gold performed better than the benchmark", presentation.winnerText)
    }

    @Test
    fun winnerBenchmarkMapsCorrectSummary() {
        val presentation = mapSuccess(
            sellMoney = Money(110_000L, CurrencyCode.IRT_OLD),
        )

        assertEquals("The fixed-income benchmark outperformed gold.", presentation.summaryMessage)
        assertEquals("The benchmark performed better than gold", presentation.winnerText)
    }

    @Test
    fun winnerEqualMapsCorrectSummary() {
        val presentation = mapSuccess(
            sellMoney = Money(120_000L, CurrencyCode.IRT_OLD),
        )

        assertEquals("Gold and the fixed-income benchmark performed equally.", presentation.summaryMessage)
        assertEquals("Gold and benchmark performed equally", presentation.winnerText)
    }

    @Test
    fun negativeDifferenceAndProfitFormatCorrectly() {
        val presentation = mapSuccess(
            sellMoney = Money(96_700L, CurrencyCode.IRT_OLD),
            annualBenchmarkReturnRate = DecimalAmount.ZERO,
        )

        assertEquals("-3,300 IRT_OLD", presentation.goldProfitLossText)
        assertEquals("0 IRT_OLD", presentation.benchmarkProfitText)
        assertEquals("-3,300 IRT_OLD", presentation.differenceText)
        assertEquals("-3.30%", presentation.goldReturnRateText)
        assertEquals("-3.30%", presentation.returnRateDifferenceText)
    }

    @Test
    fun warningAndAssumptionMessagesAreExposed() {
        val presentation = mapSuccess(
            buyFees = listOf(assetQuantityFee()),
        )

        assertTrue(
            presentation.warningMessages.any {
                it.contains("ASSET_QUANTITY_FEE_REPORTED_SEPARATELY")
            },
        )
        assertTrue(
            presentation.assumptionMessages.any {
                it.contains("comparison uses realized gold profit/loss")
            },
        )
    }

    @Test
    fun validationFailureMapsToFailureStatusAndErrorMessages() {
        val presentation = mapper.map(
            AnalyzeGoldInvestmentResult.ValidationFailure(
                errors = listOf(
                    AnalyzeGoldInvestmentError(
                        code = AnalyzeGoldInvestmentErrorCode.BENCHMARK_CALCULATION_FAILED,
                        message = "benchmark calculation failed: NEGATIVE_ANNUAL_RETURN_RATE",
                    ),
                ),
            ),
        )

        assertEquals(GoldInvestmentAnalysisStatus.FAILURE, presentation.status)
        assertEquals("Analysis could not be completed", presentation.title)
        assertEquals("Please review the analysis inputs and try again.", presentation.summaryMessage)
        assertEquals(
            listOf("benchmark calculation failed: NEGATIVE_ANNUAL_RETURN_RATE"),
            presentation.errorMessages,
        )
        assertNull(presentation.goldProfitLossText)
        assertNull(presentation.benchmarkProfitText)
        assertNull(presentation.differenceText)
        assertNull(presentation.winnerText)
        assertNull(presentation.goldReturnRateText)
        assertNull(presentation.benchmarkReturnRateText)
        assertNull(presentation.returnRateDifferenceText)
    }

    @Test
    fun mapperDoesNotRequireUiDatabaseRepositoryOrFreshCalculationForFailures() {
        val failure = AnalyzeGoldInvestmentResult.ValidationFailure(
            errors = listOf(
                AnalyzeGoldInvestmentError(
                    code = AnalyzeGoldInvestmentErrorCode.GOLD_CALCULATION_FAILED,
                    message = "gold calculation failed",
                ),
            ),
        )

        val presentation = mapper.map(failure)

        assertEquals(GoldInvestmentAnalysisStatus.FAILURE, presentation.status)
        assertEquals(listOf("gold calculation failed"), presentation.errorMessages)
    }

    private fun mapSuccess(
        sellMoney: Money = Money(130_000L, CurrencyCode.IRT_OLD),
        annualBenchmarkReturnRate: DecimalAmount = DecimalAmount(unscaledValue = 20L, scale = 2),
        buyFees: List<Fee> = emptyList(),
    ): GoldInvestmentAnalysisPresentation {
        return mapper.map(
            analyzeSuccess(
                sellMoney = sellMoney,
                annualBenchmarkReturnRate = annualBenchmarkReturnRate,
                buyFees = buyFees,
            ),
        )
    }

    private fun analyzeSuccess(
        sellMoney: Money,
        annualBenchmarkReturnRate: DecimalAmount,
        buyFees: List<Fee>,
    ): AnalyzeGoldInvestmentResult.Success {
        val result = useCase(
            AnalyzeGoldInvestmentInput(
                buyTransaction = transaction(
                    id = "buy-1",
                    transactionType = InvestmentTransactionType.BUY,
                    settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                    fees = buyFees,
                ),
                sellTransaction = transaction(
                    id = "sell-1",
                    transactionType = InvestmentTransactionType.SELL,
                    settlementMoney = sellMoney,
                ),
                annualBenchmarkReturnRate = annualBenchmarkReturnRate,
                holdingDays = 365,
            ),
        )
        return when (result) {
            is AnalyzeGoldInvestmentResult.Success -> result
            is AnalyzeGoldInvestmentResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun transaction(
        id: String,
        transactionType: InvestmentTransactionType,
        settlementMoney: Money,
        fees: List<Fee> = emptyList(),
    ): InvestmentTransaction {
        return InvestmentTransaction(
            id = id,
            transactionType = transactionType,
            tradedAsset = AssetQuantity(
                amount = DecimalAmount.fromWhole(1L),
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
}
