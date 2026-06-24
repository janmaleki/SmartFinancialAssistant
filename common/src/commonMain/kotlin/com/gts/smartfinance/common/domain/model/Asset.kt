package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

@Summary("Supported asset category for portfolio holdings.")
@Serializable
enum class AssetType {
    PHYSICAL_GOLD,
    DIGITAL_GOLD,
    GOLD_FUND,
    FIAT_CASH,
    STABLECOIN,
    CRYPTO,
    FIXED_INCOME_FUND,
}

@Summary("Stable catalog definition for a tradable or holdable asset.")
@Serializable
data class Asset(
    @Summary("Stable identifier of the asset in the asset catalog.")
    val id: String,
    @Summary("Business category of this asset.")
    val type: AssetType,
    @Summary("Short market or product symbol for the asset.")
    val symbol: String,
    @Summary("Human-readable asset name for display.")
    val displayName: String,
    @Summary("Default fractional precision for quantities of this asset.")
    val defaultPrecision: Int,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(symbol.isNotBlank()) { "symbol must not be blank" }
        require(displayName.isNotBlank()) { "displayName must not be blank" }
        require(defaultPrecision >= 0) { "defaultPrecision must be zero or greater" }
    }
}

@Summary("Exact quantity of an asset referenced by catalog id.")
@Serializable
data class AssetQuantity(
    @Summary("Exact asset quantity using DecimalAmount precision.")
    val amount: DecimalAmount,
    @Summary("Stable identifier of the asset in the asset catalog.")
    val assetId: String,
) {
    init {
        require(assetId.isNotBlank()) { "assetId must not be blank" }
    }
}

object AssetIds {
    const val PHYSICAL_GOLD_GRAM = "asset.physical_gold.gram"
    const val DIGITAL_GOLD_GRAM = "asset.digital_gold.gram"
    const val XAUT = "asset.crypto.xaut"
    const val GOLD_FUND_UNIT = "asset.gold_fund.unit"
    const val IRR_OLD_CASH = "asset.fiat_cash.irr_old"
    const val IRR_NEW_CASH = "asset.fiat_cash.irr_new"
    const val IRT_OLD_CASH = "asset.fiat_cash.irt_old"
    const val IRT_NEW_CASH = "asset.fiat_cash.irt_new"
    const val USD_CASH = "asset.fiat_cash.usd"
    const val EUR_CASH = "asset.fiat_cash.eur"
    const val USDT_STABLECOIN = "asset.stablecoin.usdt"
    const val FIXED_INCOME_FUND_UNIT = "asset.fixed_income_fund.unit"
}
