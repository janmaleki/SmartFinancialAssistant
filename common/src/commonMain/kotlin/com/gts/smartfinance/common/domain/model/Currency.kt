package com.gts.smartfinance.common.domain.model

import com.gts.smartfinance.common.domain.annotation.Summary
import kotlinx.serialization.Serializable

@Summary("Supported currency code for money and valuation.")
@Serializable
enum class CurrencyCode {
    IRR_OLD,
    IRR_NEW,
    IRT_OLD,
    IRT_NEW,
    USD,
    EUR,
    USDT,
}

@Summary("Business definition for interpreting a currency code.")
@Serializable
data class CurrencyDefinition(
    @Summary("Stable currency code used by domain models.")
    val code: CurrencyCode,
    @Summary("Human-readable currency name for display.")
    val displayName: String,
    @Summary("Short currency symbol or market code.")
    val symbol: String,
    @Summary("Number of fractional minor units used by Money.amountMinor.")
    val minorUnit: Int,
    @Summary("Optional redenomination metadata for related currency versions.")
    val redenomination: CurrencyRedenominationMetadata? = null,
) {
    init {
        require(displayName.isNotBlank()) { "displayName must not be blank" }
        require(symbol.isNotBlank()) { "symbol must not be blank" }
        require(minorUnit >= 0) { "minorUnit must be zero or greater" }
    }
}

@Summary("Metadata describing explicit currency redenomination rules.")
@Serializable
data class CurrencyRedenominationMetadata(
    @Summary("Currency family that shares a redenomination context.")
    val group: String,
    @Summary("Whether this currency is an old or new version.")
    val version: CurrencyVersion,
    @Summary("Base currency used for explicit conversion rules.")
    val baseCurrency: CurrencyCode?,
    @Summary("Base currency units represented by one unit of this currency.")
    val baseUnitsPerUnit: Long?,
    @Summary("Short calculation note for redenomination safety.")
    val calculationNote: String,
) {
    init {
        require(group.isNotBlank()) { "group must not be blank" }
        require(baseUnitsPerUnit == null || baseUnitsPerUnit > 0L) { "baseUnitsPerUnit must be positive" }
        require(calculationNote.isNotBlank()) { "calculationNote must not be blank" }
    }
}

@Summary("Version marker for redenominated currency families.")
@Serializable
enum class CurrencyVersion {
    OLD,
    NEW,
}

object CurrencyDefinitions {
    private const val IRR_OLD_PER_IRR_NEW = 10_000L
    private const val IRR_OLD_PER_IRT_OLD = 10L

    val all: List<CurrencyDefinition> = listOf(
        CurrencyDefinition(
            code = CurrencyCode.IRR_OLD,
            displayName = "Iranian rial",
            symbol = "IRR",
            minorUnit = 0,
            redenomination = CurrencyRedenominationMetadata(
                group = "IR",
                version = CurrencyVersion.OLD,
                baseCurrency = CurrencyCode.IRR_OLD,
                baseUnitsPerUnit = 1L,
                calculationNote = "Base legacy Iranian currency unit.",
            ),
        ),
        CurrencyDefinition(
            code = CurrencyCode.IRR_NEW,
            displayName = "Iranian rial (redenominated)",
            symbol = "IRR",
            minorUnit = 0,
            redenomination = CurrencyRedenominationMetadata(
                group = "IR",
                version = CurrencyVersion.NEW,
                baseCurrency = CurrencyCode.IRR_OLD,
                baseUnitsPerUnit = IRR_OLD_PER_IRR_NEW,
                calculationNote = "1 IRR_NEW = 10,000 IRR_OLD.",
            ),
        ),
        CurrencyDefinition(
            code = CurrencyCode.IRT_OLD,
            displayName = "Iranian toman",
            symbol = "IRT",
            minorUnit = 0,
            redenomination = CurrencyRedenominationMetadata(
                group = "IR",
                version = CurrencyVersion.OLD,
                baseCurrency = CurrencyCode.IRR_OLD,
                baseUnitsPerUnit = IRR_OLD_PER_IRT_OLD,
                calculationNote = "1 IRT_OLD = 10 IRR_OLD.",
            ),
        ),
        CurrencyDefinition(
            code = CurrencyCode.IRT_NEW,
            displayName = "Iranian toman (redenominated)",
            symbol = "IRT",
            minorUnit = 0,
            redenomination = CurrencyRedenominationMetadata(
                group = "IR",
                version = CurrencyVersion.NEW,
                baseCurrency = null,
                baseUnitsPerUnit = null,
                calculationNote = "Do not use IRT_NEW for calculation until its legal conversion rule is explicit.",
            ),
        ),
        CurrencyDefinition(
            code = CurrencyCode.USD,
            displayName = "United States dollar",
            symbol = "USD",
            minorUnit = 2,
        ),
        CurrencyDefinition(
            code = CurrencyCode.EUR,
            displayName = "Euro",
            symbol = "EUR",
            minorUnit = 2,
        ),
        CurrencyDefinition(
            code = CurrencyCode.USDT,
            displayName = "Tether USD",
            symbol = "USDT",
            minorUnit = 6,
        ),
    )

    private val definitionsByCode: Map<CurrencyCode, CurrencyDefinition> = all.associateBy { it.code }

    fun definitionFor(code: CurrencyCode): CurrencyDefinition {
        return definitionsByCode.getValue(code)
    }
}

@Summary("Money amount in a specific supported currency.")
@Serializable
data class Money(
    @Summary("Amount stored in the currency minor unit defined by CurrencyDefinition.minorUnit.")
    val amountMinor: Long,
    @Summary("Currency of this money amount.")
    val currency: CurrencyCode,
)
