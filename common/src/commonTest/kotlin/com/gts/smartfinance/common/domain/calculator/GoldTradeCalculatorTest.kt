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
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoldTradeCalculatorTest {

    @Test
    fun buyOnlyCalculationReturnsGrossFeesAndNetCost() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(Money(100_000L, CurrencyCode.IRT_OLD), result.buy.grossSettlementMoney)
        assertEquals(Money(0L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.totalMoneyFees)
        assertEquals(Money(100_000L, CurrencyCode.IRT_OLD), result.buy.netMoney)
        assertNull(result.sell)
        assertNull(result.netProfitLoss)
        assertNull(result.returnRate)
        assertTrue(
            result.assumptions.any {
                it.code == CalculationAssumptionCode.SETTLEMENT_MONEY_IS_GROSS
            },
        )
    }

    @Test
    fun buyAndSellProfitIncludesFees() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(1_000L)),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(130_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(2_000L)),
            ),
        )

        assertEquals(Money(101_000L, CurrencyCode.IRT_OLD), result.buy.netMoney)
        assertEquals(Money(128_000L, CurrencyCode.IRT_OLD), result.sell?.netMoney)
        assertEquals(Money(27_000L, CurrencyCode.IRT_OLD), result.netProfitLoss)
        assertEquals("0.267326", result.returnRate?.toPlainString())
    }

    @Test
    fun returnRateIsDecimalRateNotDisplayPercent() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                settlementMoney = Money(110_000L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(DecimalAmount(unscaledValue = 100_000L, scale = 6), result.returnRate)
        assertEquals("0.100000", result.returnRate?.toPlainString())
    }

    @Test
    fun buyAndSellLossIncludesFees() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(1L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(1_000L)),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(1L),
                settlementMoney = Money(90_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(2_000L)),
            ),
        )

        assertEquals(Money(88_000L, CurrencyCode.IRT_OLD), result.sell?.netMoney)
        assertEquals(Money(-13_000L, CurrencyCode.IRT_OLD), result.netProfitLoss)
        assertEquals("-0.128712", result.returnRate?.toPlainString())
    }

    @Test
    fun moneyFeeIsAddedToBuyCostAndSubtractedFromSellProceeds() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(5_000L)),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                settlementMoney = Money(120_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(3_000L)),
            ),
        )

        assertEquals(Money(5_000L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.moneyFees)
        assertEquals(Money(105_000L, CurrencyCode.IRT_OLD), result.buy.netMoney)
        assertEquals(Money(3_000L, CurrencyCode.IRT_OLD), result.sell?.feeBreakdown?.moneyFees)
        assertEquals(Money(117_000L, CurrencyCode.IRT_OLD), result.sell?.netMoney)
    }

    @Test
    fun percentageFeeIsAppliedToGrossSettlementMoney() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(percentageFee(percent = 1L)),
            ),
        )

        assertEquals(Money(1_000L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.percentageFees)
        assertEquals(Money(101_000L, CurrencyCode.IRT_OLD), result.buy.netMoney)
    }

    @Test
    fun mixedMoneyAndPercentageFeesAreAggregated() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(200_000L, CurrencyCode.IRT_OLD),
                fees = listOf(
                    moneyFee(2_500L),
                    percentageFee(percent = 1L),
                ),
            ),
        )

        assertEquals(Money(2_500L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.moneyFees)
        assertEquals(Money(2_000L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.percentageFees)
        assertEquals(Money(4_500L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.totalMoneyFees)
        assertEquals(Money(204_500L, CurrencyCode.IRT_OLD), result.buy.netMoney)
    }

    @Test
    fun partialSellUsesProportionalBuyCost() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(2L),
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(2_000L)),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(1L),
                settlementMoney = Money(70_000L, CurrencyCode.IRT_OLD),
                fees = listOf(moneyFee(1_000L)),
            ),
        )

        assertEquals(Money(51_000L, CurrencyCode.IRT_OLD), result.allocatedBuyCost)
        assertEquals(Money(69_000L, CurrencyCode.IRT_OLD), result.sell?.netMoney)
        assertEquals(Money(18_000L, CurrencyCode.IRT_OLD), result.netProfitLoss)
    }

    @Test
    fun differentBuyAndSellAssetIdIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                assetId = AssetIds.DIGITAL_GOLD_18K_GRAM,
            ),
        )

        assertEquals(CalculationValidationErrorCode.BUY_AND_SELL_ASSET_MISMATCH, result.errors.single().code)
    }

    @Test
    fun differentBuyAndSellCurrencyIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                settlementMoney = Money(120_000L, CurrencyCode.USD),
            ),
        )

        assertEquals(CalculationValidationErrorCode.BUY_AND_SELL_CURRENCY_MISMATCH, result.errors.single().code)
    }

    @Test
    fun zeroSettlementMoneyIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(0L, CurrencyCode.IRT_OLD),
                unitPriceMoney = Money(1L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(CalculationValidationErrorCode.NON_POSITIVE_SETTLEMENT_MONEY, result.errors.single().code)
    }

    @Test
    fun negativeSettlementMoneyIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(-1L, CurrencyCode.IRT_OLD),
                unitPriceMoney = Money(1L, CurrencyCode.IRT_OLD),
            ),
        )

        assertEquals(CalculationValidationErrorCode.NON_POSITIVE_SETTLEMENT_MONEY, result.errors.single().code)
    }

    @Test
    fun unitPriceCurrencyMismatchIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                unitPriceMoney = Money(100_000L, CurrencyCode.USD),
            ),
        )

        assertEquals(CalculationValidationErrorCode.UNIT_PRICE_CURRENCY_MISMATCH, result.errors.single().code)
    }

    @Test
    fun unitPriceAssetMismatchIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
                unitPriceAssetId = AssetIds.PHYSICAL_GOLD_24K_GRAM,
            ),
        )

        assertEquals(CalculationValidationErrorCode.UNIT_PRICE_ASSET_MISMATCH, result.errors.single().code)
    }

    @Test
    fun unitPricePerAssetAmountZeroIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                unitPriceQuantity = DecimalAmount.ZERO,
            ),
        )

        assertEquals(CalculationValidationErrorCode.NON_POSITIVE_UNIT_PRICE_QUANTITY, result.errors.single().code)
    }

    @Test
    fun sellQuantityGreaterThanBuyQuantityIsRejected() {
        val result = calculateFailure(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.fromWhole(1L),
            ),
            sell = transaction(
                id = "sell-1",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount.fromWhole(2L),
            ),
        )

        assertEquals(CalculationValidationErrorCode.SELL_QUANTITY_EXCEEDS_BUY_QUANTITY, result.errors.single().code)
    }

    @Test
    fun investmentTransactionRejectsZeroOrNegativeQuantityBeforeCalculation() {
        assertFailsWith<IllegalArgumentException> {
            transaction(
                id = "zero-buy",
                transactionType = InvestmentTransactionType.BUY,
                quantity = DecimalAmount.ZERO,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            transaction(
                id = "negative-sell",
                transactionType = InvestmentTransactionType.SELL,
                quantity = DecimalAmount(unscaledValue = -1L, scale = 0),
            )
        }
    }

    @Test
    fun assetQuantityFeeIsReportedSeparately() {
        val result = calculateSuccess(
            buy = transaction(
                id = "buy-1",
                transactionType = InvestmentTransactionType.BUY,
                settlementMoney = Money(100_000L, CurrencyCode.IRT_OLD),
                fees = listOf(
                    Fee(
                        type = FeeType.ASSET_QUANTITY,
                        chargedAssetQuantity = AssetQuantity(
                            amount = DecimalAmount(unscaledValue = 5L, scale = 3),
                            assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
                        ),
                    ),
                ),
            ),
        )

        assertEquals(Money(0L, CurrencyCode.IRT_OLD), result.buy.feeBreakdown.totalMoneyFees)
        assertEquals("0.005", result.buy.feeBreakdown.assetQuantityFees.single().amount.toPlainString())
        assertTrue(
            result.warnings.any {
                it.code == CalculationWarningCode.ASSET_QUANTITY_FEE_REPORTED_SEPARATELY
            },
        )
    }

    private fun calculateSuccess(
        buy: InvestmentTransaction,
        sell: InvestmentTransaction? = null,
    ): GoldTradeCalculationResult.Success {
        return when (val result = GoldTradeCalculator.calculate(GoldTradeCalculationInput(buy, sell))) {
            is GoldTradeCalculationResult.Success -> result
            is GoldTradeCalculationResult.ValidationFailure -> error("Expected success, got ${result.errors}")
        }
    }

    private fun calculateFailure(
        buy: InvestmentTransaction,
        sell: InvestmentTransaction? = null,
    ): GoldTradeCalculationResult.ValidationFailure {
        return when (val result = GoldTradeCalculator.calculate(GoldTradeCalculationInput(buy, sell))) {
            is GoldTradeCalculationResult.Success -> error("Expected validation failure, got $result")
            is GoldTradeCalculationResult.ValidationFailure -> result
        }
    }

    private fun transaction(
        id: String,
        transactionType: InvestmentTransactionType,
        quantity: DecimalAmount = DecimalAmount.fromWhole(1L),
        settlementMoney: Money = Money(100_000L, CurrencyCode.IRT_OLD),
        fees: List<Fee> = emptyList(),
        assetId: String = AssetIds.PHYSICAL_GOLD_18K_GRAM,
        unitPriceMoney: Money = settlementMoney,
        unitPriceAssetId: String = assetId,
        unitPriceQuantity: DecimalAmount = DecimalAmount.fromWhole(1L),
    ): InvestmentTransaction {
        return InvestmentTransaction(
            id = id,
            transactionType = transactionType,
            tradedAsset = AssetQuantity(
                amount = quantity,
                assetId = assetId,
            ),
            settlementMoney = settlementMoney,
            unitPrice = Price(
                money = unitPriceMoney,
                perAsset = AssetQuantity(
                    amount = unitPriceQuantity,
                    assetId = unitPriceAssetId,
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

    private fun percentageFee(percent: Long): Fee {
        return Fee(
            type = FeeType.PERCENTAGE,
            percentageRate = DecimalAmount(unscaledValue = percent, scale = 2),
        )
    }
}
