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

@Summary("Gold-related details that distinguish pricing and valuation.")
@Serializable
data class GoldSpecification(
    @Summary("Gold purity such as 18K, 24K, or explicit fineness.")
    val purity: GoldPurity,
    @Summary("Gold trading unit such as gram, coin, fund unit, or token.")
    val unit: GoldUnit,
)

@Summary("Gold purity represented without floating point values.")
@Serializable
data class GoldPurity(
    @Summary("Optional karat value, commonly 18 or 24 in Iran.")
    val karat: Int?,
    @Summary("Pure gold parts per 1000, such as 750 for 18K.")
    val finenessPerThousand: Int,
    @Summary("Short purity label used in reports and asset names.")
    val label: String,
) {
    init {
        require(karat == null || karat in 1..24) { "karat must be between 1 and 24" }
        require(finenessPerThousand in 1..1000) { "finenessPerThousand must be between 1 and 1000" }
        require(label.isNotBlank()) { "label must not be blank" }
    }

    companion object {
        val KARAT_18 = GoldPurity(karat = 18, finenessPerThousand = 750, label = "18K")
        /**
         * Nominal 24K purity model. Exact products can later use custom fineness values such as 995 or 999.
         */
        val KARAT_24 = GoldPurity(karat = 24, finenessPerThousand = 1000, label = "24K")

        fun custom(
            finenessPerThousand: Int,
            label: String,
            karat: Int? = null,
        ): GoldPurity {
            return GoldPurity(
                karat = karat,
                finenessPerThousand = finenessPerThousand,
                label = label,
            )
        }
    }
}

@Summary("Gold unit used to define separate gold assets.")
@Serializable
enum class GoldUnit {
    GRAM,
    MILLIGRAM,
    COIN,
    FUND_UNIT,
    TOKEN,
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
    @Summary("Optional gold metadata; 18K and 24K gold are separate assets.")
    val goldSpecification: GoldSpecification? = null,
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
    const val PHYSICAL_GOLD_18K_GRAM = "asset.physical_gold.18k.gram"
    const val PHYSICAL_GOLD_24K_GRAM = "asset.physical_gold.24k.gram"
    const val DIGITAL_GOLD_18K_GRAM = "asset.digital_gold.18k.gram"
    const val DIGITAL_GOLD_24K_GRAM = "asset.digital_gold.24k.gram"

    @Deprecated(
        message = "Use PHYSICAL_GOLD_18K_GRAM or PHYSICAL_GOLD_24K_GRAM so purity is explicit.",
        replaceWith = ReplaceWith("PHYSICAL_GOLD_18K_GRAM"),
    )
    const val PHYSICAL_GOLD_GRAM = "asset.physical_gold.gram"

    @Deprecated(
        message = "Use DIGITAL_GOLD_18K_GRAM or DIGITAL_GOLD_24K_GRAM so purity is explicit.",
        replaceWith = ReplaceWith("DIGITAL_GOLD_18K_GRAM"),
    )
    const val DIGITAL_GOLD_GRAM = "asset.digital_gold.gram"

    const val XAUT = "asset.digital_gold.xaut"
    const val GOLD_FUND_UNIT = "asset.gold_fund.unit"
    const val IRR_NEW_CASH = "asset.fiat_cash.irr_new"
    const val IRT_NEW_CASH = "asset.fiat_cash.irt_new"
    const val USD_CASH = "asset.fiat_cash.usd"
    const val EUR_CASH = "asset.fiat_cash.eur"
    const val USDT_STABLECOIN = "asset.stablecoin.usdt"
    const val FIXED_INCOME_FUND_UNIT = "asset.fixed_income_fund.unit"
}
