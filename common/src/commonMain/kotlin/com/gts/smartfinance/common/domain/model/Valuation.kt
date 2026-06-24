package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

@Summary("Currency-to-currency exchange rate captured at a point in time.")
@Serializable
data class ExchangeRate(
    @Summary("Currency being converted from.")
    val fromCurrency: CurrencyCode,
    @Summary("Currency being converted to.")
    val toCurrency: CurrencyCode,
    @Summary("Exact conversion rate from source to target currency.")
    val rate: DecimalAmount,
    @Summary("Timestamp when this exchange rate was captured.")
    val capturedAtEpochMillis: Long,
)

@Summary("Market value of an asset quantity in money.")
@Serializable
data class MarketPrice(
    @Summary("Asset quantity being priced.")
    val assetQuantity: AssetQuantity,
    @Summary("Money value for the asset quantity.")
    val price: Money,
    @Summary("Timestamp when this market price was captured.")
    val capturedAtEpochMillis: Long,
)

@Summary("Inputs used to value assets and compare currencies.")
@Serializable
data class ValuationContext(
    @Summary("Currency used for reports and comparisons.")
    val reportingCurrency: CurrencyCode,
    @Summary("Currency exchange rates available for valuation.")
    val exchangeRates: List<ExchangeRate>,
    @Summary("Asset market prices available for valuation.")
    val marketPrices: List<MarketPrice> = emptyList(),
    @Summary("Timestamp when this valuation context was captured.")
    val capturedAtEpochMillis: Long,
)
