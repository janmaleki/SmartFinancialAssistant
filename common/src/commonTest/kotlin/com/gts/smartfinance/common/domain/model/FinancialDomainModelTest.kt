package com.gts.smartfinance.common.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FinancialDomainModelTest {

    @Test
    fun moneyCreationKeepsMinorAmountAndCurrency() {
        val money = Money(amountMinor = 1_250_000L, currency = CurrencyCode.IRT_OLD)

        assertEquals(1_250_000L, money.amountMinor)
        assertEquals(CurrencyCode.IRT_OLD, money.currency)
    }

    @Test
    fun currencyDefinitionsIncludeRequiredMvpCurrencies() {
        assertEquals(0, CurrencyDefinitions.definitionFor(CurrencyCode.IRR_OLD).minorUnit)
        assertEquals(CurrencyVersion.NEW, CurrencyDefinitions.definitionFor(CurrencyCode.IRR_NEW).redenomination?.version)
        assertEquals(2, CurrencyDefinitions.definitionFor(CurrencyCode.USD).minorUnit)
        assertEquals(6, CurrencyDefinitions.definitionFor(CurrencyCode.USDT).minorUnit)
    }

    @Test
    fun decimalAmountFormatsPlainDecimalValues() {
        assertEquals("123.45", DecimalAmount(unscaledValue = 12_345L, scale = 2).toPlainString())
        assertEquals("0.001", DecimalAmount(unscaledValue = 1L, scale = 3).toPlainString())
        assertEquals("-98.70", DecimalAmount(unscaledValue = -9_870L, scale = 2).toPlainString())
    }

    @Test
    fun decimalAmountComparesValuesWithSameScale() {
        val smaller = DecimalAmount(unscaledValue = 100L, scale = 2)
        val larger = DecimalAmount(unscaledValue = 101L, scale = 2)
        val zero = DecimalAmount.ZERO

        assertTrue(smaller < larger)
        assertTrue(larger.isPositive)
        assertTrue(zero.isZero)
        assertFalse(smaller.isNegative)
    }

    @Test
    fun oldRialToNewRialExactConversionExposesNoRemainder() {
        val result = IranianCurrencyRedenomination.oldRialToNewRial(oldRialMinor = 20_000L)

        assertEquals(Money(20_000L, CurrencyCode.IRR_OLD), result.sourceMoney)
        assertEquals(Money(2L, CurrencyCode.IRR_NEW), result.convertedMoney)
        assertEquals(Money(0L, CurrencyCode.IRR_OLD), result.remainder)
        assertTrue(result.isExact)
    }

    @Test
    fun oldRialToNewRialConversionExposesRemainder() {
        val result = IranianCurrencyRedenomination.oldRialToNewRial(oldRialMinor = 20_001L)

        assertEquals(Money(2L, CurrencyCode.IRR_NEW), result.convertedMoney)
        assertEquals(Money(1L, CurrencyCode.IRR_OLD), result.remainder)
        assertFalse(result.isExact)
    }

    @Test
    fun oldTomanToOldRialConversionIsExact() {
        val result = IranianCurrencyRedenomination.oldTomanToOldRial(oldTomanMinor = 15L)

        assertEquals(Money(15L, CurrencyCode.IRT_OLD), result.sourceMoney)
        assertEquals(Money(150L, CurrencyCode.IRR_OLD), result.convertedMoney)
        assertTrue(result.isExact)
    }

    @Test
    fun multiplicationCurrencyConversionRejectsLongOverflow() {
        assertFailsWith<IllegalArgumentException> {
            IranianCurrencyRedenomination.newRialToOldRial(Long.MAX_VALUE / 10_000L + 1L)
        }
    }

    @Test
    fun samplePriceForOneGramOfGoldUsesMoneyAndAssetQuantity() {
        val price = Price(
            money = Money(amountMinor = 35_000_000L, currency = CurrencyCode.IRT_OLD),
            perAsset = AssetQuantity(
                amount = DecimalAmount.fromWhole(1L),
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            ),
        )

        assertEquals(CurrencyCode.IRT_OLD, price.money.currency)
        assertEquals(AssetIds.PHYSICAL_GOLD_18K_GRAM, price.perAsset.assetId)
        assertEquals("1", price.perAsset.amount.toPlainString())
    }

    @Test
    fun sampleFeeAsMoney() {
        val fee = Fee(
            type = FeeType.MONEY,
            moneyAmount = Money(amountMinor = 25_000L, currency = CurrencyCode.IRT_OLD),
        )

        assertEquals(FeeType.MONEY, fee.type)
        assertEquals(Money(25_000L, CurrencyCode.IRT_OLD), fee.moneyAmount)
    }

    @Test
    fun sampleFeeAsPercentage() {
        val fee = Fee(
            type = FeeType.PERCENTAGE,
            percentageRate = DecimalAmount(unscaledValue = 15L, scale = 4),
        )

        assertEquals(FeeType.PERCENTAGE, fee.type)
        assertEquals("0.0015", fee.percentageRate?.toPlainString())
    }

    @Test
    fun sampleFeeAsAssetQuantity() {
        val fee = Fee(
            type = FeeType.ASSET_QUANTITY,
            chargedAssetQuantity = AssetQuantity(
                amount = DecimalAmount(unscaledValue = 5L, scale = 3),
                assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            ),
        )

        assertEquals(FeeType.ASSET_QUANTITY, fee.type)
        assertEquals("0.005", fee.chargedAssetQuantity?.amount?.toPlainString())
    }

    @Test
    fun feeRejectsMultiplePopulatedValueFields() {
        assertFailsWith<IllegalArgumentException> {
            Fee(
                type = FeeType.MONEY,
                moneyAmount = Money(amountMinor = 25_000L, currency = CurrencyCode.IRT_OLD),
                percentageRate = DecimalAmount(unscaledValue = 15L, scale = 4),
            )
        }

        assertFailsWith<IllegalArgumentException> {
            Fee(
                type = FeeType.ASSET_QUANTITY,
                moneyAmount = Money(amountMinor = 25_000L, currency = CurrencyCode.IRT_OLD),
                chargedAssetQuantity = AssetQuantity(
                    amount = DecimalAmount(unscaledValue = 5L, scale = 3),
                    assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
                ),
            )
        }
    }

    @Test
    fun assetIdsIncludeRedenominatedFiatAndGoldFundUnits() {
        assertEquals("asset.fiat_cash.irr_new", AssetIds.IRR_NEW_CASH)
        assertEquals("asset.fiat_cash.irt_new", AssetIds.IRT_NEW_CASH)
        assertEquals("asset.fiat_cash.eur", AssetIds.EUR_CASH)
        assertEquals("asset.gold_fund.unit", AssetIds.GOLD_FUND_UNIT)
    }

    @Test
    fun valuationContextCanHoldExchangeRatesAndAssetMarketPrices() {
        val capturedAt = 1_700_000_000_000L
        val context = ValuationContext(
            reportingCurrency = CurrencyCode.USD,
            exchangeRates = listOf(
                ExchangeRate(
                    fromCurrency = CurrencyCode.USDT,
                    toCurrency = CurrencyCode.USD,
                    rate = DecimalAmount(unscaledValue = 1_000_000L, scale = 6),
                    capturedAtEpochMillis = capturedAt,
                ),
            ),
            marketPrices = listOf(
                MarketPrice(
                    assetQuantity = AssetQuantity(
                        amount = DecimalAmount.fromWhole(1L),
                        assetId = AssetIds.PHYSICAL_GOLD_24K_GRAM,
                    ),
                    price = Money(amountMinor = 7_500L, currency = CurrencyCode.USD),
                    capturedAtEpochMillis = capturedAt,
                ),
            ),
            capturedAtEpochMillis = capturedAt,
        )

        assertEquals(1, context.exchangeRates.size)
        assertEquals(1, context.marketPrices.size)
        assertEquals(AssetIds.PHYSICAL_GOLD_24K_GRAM, context.marketPrices.first().assetQuantity.assetId)
    }

    @Test
    fun createsPhysicalGold18KAsset() {
        val asset = Asset(
            id = AssetIds.PHYSICAL_GOLD_18K_GRAM,
            type = AssetType.PHYSICAL_GOLD,
            symbol = "XAU-18K-G",
            displayName = "Physical gold 18K gram",
            defaultPrecision = 3,
            goldSpecification = GoldSpecification(
                purity = GoldPurity.KARAT_18,
                unit = GoldUnit.GRAM,
            ),
        )

        assertEquals(18, asset.goldSpecification?.purity?.karat)
        assertEquals(750, asset.goldSpecification?.purity?.finenessPerThousand)
        assertEquals(GoldUnit.GRAM, asset.goldSpecification?.unit)
    }

    @Test
    fun createsPhysicalGold24KAssetWithDifferentStableId() {
        val asset = Asset(
            id = AssetIds.PHYSICAL_GOLD_24K_GRAM,
            type = AssetType.PHYSICAL_GOLD,
            symbol = "XAU-24K-G",
            displayName = "Physical gold 24K gram",
            defaultPrecision = 3,
            goldSpecification = GoldSpecification(
                purity = GoldPurity.KARAT_24,
                unit = GoldUnit.GRAM,
            ),
        )

        assertEquals(24, asset.goldSpecification?.purity?.karat)
        assertEquals(1000, asset.goldSpecification?.purity?.finenessPerThousand)
        assertFalse(AssetIds.PHYSICAL_GOLD_18K_GRAM == asset.id)
    }

    @Test
    fun createsDigitalGold18KAnd24KAssetIds() {
        val digital18K = Asset(
            id = AssetIds.DIGITAL_GOLD_18K_GRAM,
            type = AssetType.DIGITAL_GOLD,
            symbol = "DG-18K-G",
            displayName = "Digital gold 18K gram",
            defaultPrecision = 3,
            goldSpecification = GoldSpecification(
                purity = GoldPurity.KARAT_18,
                unit = GoldUnit.GRAM,
            ),
        )
        val digital24K = Asset(
            id = AssetIds.DIGITAL_GOLD_24K_GRAM,
            type = AssetType.DIGITAL_GOLD,
            symbol = "DG-24K-G",
            displayName = "Digital gold 24K gram",
            defaultPrecision = 3,
            goldSpecification = GoldSpecification(
                purity = GoldPurity.KARAT_24,
                unit = GoldUnit.GRAM,
            ),
        )

        assertEquals(AssetIds.DIGITAL_GOLD_18K_GRAM, digital18K.id)
        assertEquals(AssetIds.DIGITAL_GOLD_24K_GRAM, digital24K.id)
        assertFalse(digital18K.id == digital24K.id)
    }

    @Test
    fun createsXautAsTokenizedGoldAsset() {
        val asset = Asset(
            id = AssetIds.XAUT,
            type = AssetType.DIGITAL_GOLD,
            symbol = "XAUT",
            displayName = "Tether Gold",
            defaultPrecision = 6,
            goldSpecification = GoldSpecification(
                purity = GoldPurity.KARAT_24,
                unit = GoldUnit.TOKEN,
            ),
        )

        assertEquals("asset.digital_gold.xaut", AssetIds.XAUT)
        assertEquals(AssetIds.XAUT, asset.id)
        assertEquals(AssetType.DIGITAL_GOLD, asset.type)
        assertEquals(GoldUnit.TOKEN, asset.goldSpecification?.unit)
        assertEquals(GoldPurity.KARAT_24, asset.goldSpecification?.purity)
    }

    @Test
    fun investmentTransactionRejectsZeroTradedAssetQuantity() {
        assertFailsWith<IllegalArgumentException> {
            sampleInvestmentTransaction(
                transactionType = InvestmentTransactionType.BUY,
                tradedAmount = DecimalAmount.ZERO,
            )
        }
    }

    @Test
    fun investmentTransactionRejectsNegativeTradedAssetQuantity() {
        assertFailsWith<IllegalArgumentException> {
            sampleInvestmentTransaction(
                transactionType = InvestmentTransactionType.SELL,
                tradedAmount = DecimalAmount(unscaledValue = -1L, scale = 0),
            )
        }
    }

    @Test
    fun goldFundUnitCanHaveNullGoldMetadata() {
        val asset = Asset(
            id = AssetIds.GOLD_FUND_UNIT,
            type = AssetType.GOLD_FUND,
            symbol = "GOLD-FUND",
            displayName = "Gold fund unit",
            defaultPrecision = 6,
            goldSpecification = null,
        )

        assertEquals(AssetType.GOLD_FUND, asset.type)
        assertEquals(null, asset.goldSpecification)
    }

    @Test
    fun nonGoldAssetCanHaveNullGoldMetadata() {
        val asset = Asset(
            id = AssetIds.USD_CASH,
            type = AssetType.FIAT_CASH,
            symbol = "USD",
            displayName = "United States dollar cash",
            defaultPrecision = 2,
            goldSpecification = null,
        )

        assertEquals(AssetType.FIAT_CASH, asset.type)
        assertEquals(null, asset.goldSpecification)
    }

    @Test
    fun invalidCustomGoldPurityIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            GoldPurity.custom(finenessPerThousand = 0, label = "invalid")
        }
        assertFailsWith<IllegalArgumentException> {
            GoldPurity.custom(finenessPerThousand = 1001, label = "invalid")
        }
    }

    private fun sampleInvestmentTransaction(
        transactionType: InvestmentTransactionType,
        tradedAmount: DecimalAmount,
    ): InvestmentTransaction {
        val tradedAsset = AssetQuantity(
            amount = tradedAmount,
            assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
        )
        return InvestmentTransaction(
            id = "trade-1",
            transactionType = transactionType,
            tradedAsset = tradedAsset,
            settlementMoney = Money(amountMinor = 35_000_000L, currency = CurrencyCode.IRT_OLD),
            unitPrice = Price(
                money = Money(amountMinor = 35_000_000L, currency = CurrencyCode.IRT_OLD),
                perAsset = AssetQuantity(
                    amount = DecimalAmount.fromWhole(1L),
                    assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
                ),
            ),
            fees = emptyList(),
            platformId = "platform-1",
            executedAtEpochMillis = 1_700_000_000_000L,
        )
    }
}
