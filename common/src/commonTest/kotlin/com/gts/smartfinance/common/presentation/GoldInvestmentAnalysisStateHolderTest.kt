package com.gts.smartfinance.common.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoldInvestmentAnalysisStateHolderTest {

    private val stateHolder = GoldInvestmentAnalysisStateHolder()

    @Test
    fun validFormInputReturnsAnalyzedStateWithPresentation() {
        val state = stateHolder.analyze(validInput())

        assertTrue(state.isAnalyzed)
        assertEquals(emptyList(), state.inputErrors)
        assertNotNull(state.presentation)
        assertEquals(GoldInvestmentAnalysisStatus.SUCCESS, state.presentation.status)
    }

    @Test
    fun buySellAndProfitFieldsAreMappedThroughPresentation() {
        val state = stateHolder.analyze(validInput())
        val presentation = requireNotNull(state.presentation)

        assertEquals("30,000 IRT_OLD", presentation.goldProfitLossText)
        assertEquals("20,000 IRT_OLD", presentation.benchmarkProfitText)
        assertEquals("10,000 IRT_OLD", presentation.differenceText)
    }

    @Test
    fun emptyFeeFieldsAreTreatedAsZero() {
        val emptyFeeState = stateHolder.analyze(
            validInput(
                buyFeeText = "",
                sellFeeText = "",
            ),
        )
        val zeroFeeState = stateHolder.analyze(
            validInput(
                buyFeeText = "0",
                sellFeeText = "0",
            ),
        )

        assertEquals(
            zeroFeeState.presentation?.goldProfitLossText,
            emptyFeeState.presentation?.goldProfitLossText,
        )
        assertEquals("30,000 IRT_OLD", emptyFeeState.presentation?.goldProfitLossText)
    }

    @Test
    fun invalidBuyAmountReturnsInputError() {
        val state = stateHolder.analyze(
            validInput(buyAmountText = "ten"),
        )

        assertFalseAnalyzedWithError(state, "Buy amount must be a whole number.")
    }

    @Test
    fun invalidQuantityReturnsInputError() {
        val state = stateHolder.analyze(
            validInput(quantityText = "abc"),
        )

        assertFalseAnalyzedWithError(state, "Quantity must be a valid decimal number.")
    }

    @Test
    fun negativeAmountReturnsInputError() {
        val state = stateHolder.analyze(
            validInput(buyAmountText = "-100000"),
        )

        assertFalseAnalyzedWithError(state, "Buy amount must not be negative.")
    }

    @Test
    fun percentInput20Becomes20PercentBenchmarkRate() {
        val state = stateHolder.analyze(
            validInput(annualBenchmarkRatePercentText = "20"),
        )

        assertEquals("20.00%", state.presentation?.benchmarkReturnRateText)
        assertEquals("20,000 IRT_OLD", state.presentation?.benchmarkProfitText)
    }

    @Test
    fun percentInput20Point5Becomes20Point5PercentBenchmarkRate() {
        val state = stateHolder.analyze(
            validInput(annualBenchmarkRatePercentText = "20.5"),
        )

        assertEquals("20.50%", state.presentation?.benchmarkReturnRateText)
        assertEquals("20,500 IRT_OLD", state.presentation?.benchmarkProfitText)
    }

    @Test
    fun partialDecimalQuantityIsParsedCorrectly() {
        val state = stateHolder.analyze(
            validInput(quantityText = "0.5"),
        )

        assertTrue(state.isAnalyzed)
        assertEquals(emptyList(), state.inputErrors)
        assertEquals("30,000 IRT_OLD", state.presentation?.goldProfitLossText)
    }

    @Test
    fun stateHolderDoesNotNeedUiDatabaseOrRepositoryDependencies() {
        val plainStateHolder = GoldInvestmentAnalysisStateHolder()
        val state = plainStateHolder.analyze(validInput())

        assertTrue(state.isAnalyzed)
        assertNotNull(state.presentation)
    }

    private fun validInput(
        buyAmountText: String = "100000",
        sellAmountText: String = "130000",
        quantityText: String = "1",
        buyFeeText: String = "",
        sellFeeText: String = "",
        annualBenchmarkRatePercentText: String = "20",
        holdingDaysText: String = "365",
    ): GoldInvestmentAnalysisFormInput {
        return GoldInvestmentAnalysisFormInput(
            buyAmountText = buyAmountText,
            sellAmountText = sellAmountText,
            quantityText = quantityText,
            buyFeeText = buyFeeText,
            sellFeeText = sellFeeText,
            annualBenchmarkRatePercentText = annualBenchmarkRatePercentText,
            holdingDaysText = holdingDaysText,
        )
    }

    private fun assertFalseAnalyzedWithError(
        state: GoldInvestmentAnalysisState,
        expectedError: String,
    ) {
        assertEquals(false, state.isAnalyzed)
        assertNull(state.presentation)
        assertTrue(state.inputErrors.contains(expectedError))
    }
}
