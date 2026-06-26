package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

@Summary("Money price for a specific asset quantity.")
@Serializable
data class Price(
    @Summary("Money amount paid or received for the asset quantity.")
    val money: Money,
    @Summary("Asset quantity that the money amount prices.")
    val perAsset: AssetQuantity,
)

@Summary("Supported way a transaction fee is charged.")
@Serializable
enum class FeeType {
    MONEY,
    PERCENTAGE,
    ASSET_QUANTITY,
}

@Summary("Fee charged on a trade as money, percentage, or asset quantity.")
@Serializable
data class Fee(
    @Summary("Determines which fee value field is populated.")
    val type: FeeType,
    @Summary("Money amount charged when type is MONEY.")
    val moneyAmount: Money? = null,
    /**
     * Exact decimal percentage rate. For example, 0.01 means 1%, and 0.0015 means 0.15%.
     */
    @Summary("Exact decimal percentage rate charged when type is PERCENTAGE; 0.01 means 1%, 0.0015 means 0.15%.")
    val percentageRate: DecimalAmount? = null,
    @Summary("Asset quantity charged when type is ASSET_QUANTITY.")
    val chargedAssetQuantity: AssetQuantity? = null,
) {
    init {
        when (type) {
            FeeType.MONEY -> {
                require(moneyAmount != null) { "moneyAmount is required for money fees" }
                require(percentageRate == null && chargedAssetQuantity == null) {
                    "money fees must only set moneyAmount"
                }
            }
            FeeType.PERCENTAGE -> {
                require(percentageRate != null) { "percentageRate is required for percentage fees" }
                require(moneyAmount == null && chargedAssetQuantity == null) {
                    "percentage fees must only set percentageRate"
                }
            }
            FeeType.ASSET_QUANTITY -> {
                require(chargedAssetQuantity != null) {
                    "chargedAssetQuantity is required for asset quantity fees"
                }
                require(moneyAmount == null && percentageRate == null) {
                    "asset quantity fees must only set chargedAssetQuantity"
                }
            }
        }
    }
}

@Summary("Supported platform category for trade execution.")
@Serializable
enum class PlatformType {
    MARKETPLACE,
    BROKER,
    BANK,
    FUND_PROVIDER,
    WALLET,
    OTHER,
}

@Summary("External platform where a transaction is executed.")
@Serializable
data class Platform(
    @Summary("Stable identifier of the platform.")
    val id: String,
    @Summary("Human-readable platform name.")
    val name: String,
    @Summary("Business category of the platform.")
    val type: PlatformType,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(name.isNotBlank()) { "name must not be blank" }
    }
}

@Summary("Priced investment transaction direction.")
@Serializable
enum class InvestmentTransactionType {
    BUY,
    SELL,
}

@Summary("Recorded buy or sell trade with explicit price and fees.")
@Serializable
data class InvestmentTransaction(
    @Summary("Stable identifier of this transaction.")
    val id: String,
    @Summary("Whether this priced trade is a buy or sell.")
    val transactionType: InvestmentTransactionType,
    @Summary("Asset quantity bought or sold by the trade.")
    val tradedAsset: AssetQuantity,
    @Summary("Money paid or received for the trade.")
    val settlementMoney: Money,
    @Summary("Money per asset quantity used for the trade.")
    val unitPrice: Price,
    @Summary("Fees charged by money, percentage, or asset quantity.")
    val fees: List<Fee>,
    @Summary("Stable identifier of the execution platform.")
    val platformId: String,
    @Summary("Execution timestamp in epoch milliseconds.")
    val executedAtEpochMillis: Long,
    @Summary("Optional user note for the transaction.")
    val note: String? = null,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(tradedAsset.amount.isPositive) { "tradedAsset amount must be positive" }
        require(platformId.isNotBlank()) { "platformId must not be blank" }
    }
}
