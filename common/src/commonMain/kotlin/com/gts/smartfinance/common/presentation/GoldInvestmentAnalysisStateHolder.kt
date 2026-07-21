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
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentInput
import com.gts.smartfinance.common.domain.usecase.AnalyzeGoldInvestmentUseCase
import kotlinx.serialization.Serializable

private const val MANUAL_PLATFORM_ID = "manual"
private const val DEFAULT_EXECUTED_AT_EPOCH_MILLIS = 0L

@Serializable
data class GoldInvestmentAnalysisFormInput(
    val buyAmountText: String,
    val sellAmountText: String,
    val quantityText: String,
    val buyFeeText: String,
    val sellFeeText: String,
    val annualBenchmarkRatePercentText: String,
    val holdingDaysText: String,
)

@Serializable
data class GoldInvestmentAnalysisState(
    val input: GoldInvestmentAnalysisFormInput,
    val presentation: GoldInvestmentAnalysisPresentation?,
    val inputErrors: List<String>,
    val isAnalyzed: Boolean,
)

class GoldInvestmentAnalysisStateHolder(
    private val useCase: AnalyzeGoldInvestmentUseCase = AnalyzeGoldInvestmentUseCase(),
    private val mapper: GoldInvestmentAnalysisPresentationMapper = GoldInvestmentAnalysisPresentationMapper(),
    private val executedAtEpochMillis: Long = DEFAULT_EXECUTED_AT_EPOCH_MILLIS,
) {

    fun analyze(input: GoldInvestmentAnalysisFormInput): GoldInvestmentAnalysisState {
        val parsedInput = parseInput(input)
        if (parsedInput.errors.isNotEmpty()) {
            return GoldInvestmentAnalysisState(
                input = input,
                presentation = null,
                inputErrors = parsedInput.errors,
                isAnalyzed = false,
            )
        }

        val values = parsedInput.values
            ?: return GoldInvestmentAnalysisState(
                input = input,
                presentation = null,
                inputErrors = listOf("Analysis input could not be parsed."),
                isAnalyzed = false,
            )

        val buyTransaction = transaction(
            id = "manual-buy",
            transactionType = InvestmentTransactionType.BUY,
            tradedQuantity = values.quantity,
            settlementMoney = Money(values.buyAmountMinor, CurrencyCode.IRT_OLD),
            feeAmountMinor = values.buyFeeAmountMinor,
        )
        val sellTransaction = transaction(
            id = "manual-sell",
            transactionType = InvestmentTransactionType.SELL,
            tradedQuantity = values.quantity,
            settlementMoney = Money(values.sellAmountMinor, CurrencyCode.IRT_OLD),
            feeAmountMinor = values.sellFeeAmountMinor,
        )
        val analysisResult = useCase(
            AnalyzeGoldInvestmentInput(
                buyTransaction = buyTransaction,
                sellTransaction = sellTransaction,
                annualBenchmarkReturnRate = values.annualBenchmarkReturnRate,
                holdingDays = values.holdingDays,
            ),
        )

        return GoldInvestmentAnalysisState(
            input = input,
            presentation = mapper.map(analysisResult),
            inputErrors = emptyList(),
            isAnalyzed = true,
        )
    }

    private fun transaction(
        id: String,
        transactionType: InvestmentTransactionType,
        tradedQuantity: DecimalAmount,
        settlementMoney: Money,
        feeAmountMinor: Long,
    ): InvestmentTransaction {
        val tradedAsset = AssetQuantity(
            amount = tradedQuantity,
            assetId = AssetIds.PHYSICAL_GOLD_18K_GRAM,
        )
        return InvestmentTransaction(
            id = id,
            transactionType = transactionType,
            tradedAsset = tradedAsset,
            settlementMoney = settlementMoney,
            unitPrice = Price(
                money = settlementMoney,
                perAsset = tradedAsset,
            ),
            fees = moneyFee(feeAmountMinor),
            platformId = MANUAL_PLATFORM_ID,
            executedAtEpochMillis = executedAtEpochMillis,
        )
    }

    private fun moneyFee(amountMinor: Long): List<Fee> {
        if (amountMinor == 0L) return emptyList()
        return listOf(
            Fee(
                type = FeeType.MONEY,
                moneyAmount = Money(amountMinor, CurrencyCode.IRT_OLD),
            ),
        )
    }

    private fun parseInput(input: GoldInvestmentAnalysisFormInput): ParsedInput {
        val errors = mutableListOf<String>()
        val buyAmount = parsePositiveLongAmount(input.buyAmountText, "Buy amount", errors)
        val sellAmount = parsePositiveLongAmount(input.sellAmountText, "Sell amount", errors)
        val quantity = parsePositiveDecimalAmount(input.quantityText, "Quantity", errors)
        val buyFee = parseOptionalLongAmount(input.buyFeeText, "Buy fee", errors)
        val sellFee = parseOptionalLongAmount(input.sellFeeText, "Sell fee", errors)
        val annualBenchmarkReturnRate = parsePercentToDecimalRate(
            input.annualBenchmarkRatePercentText,
            "Annual benchmark rate",
            errors,
        )
        val holdingDays = parsePositiveInt(input.holdingDaysText, "Holding days", errors)

        if (errors.isNotEmpty()) {
            return ParsedInput(values = null, errors = errors)
        }

        return ParsedInput(
            values = ParsedFormValues(
                buyAmountMinor = buyAmount ?: 0L,
                sellAmountMinor = sellAmount ?: 0L,
                quantity = quantity ?: DecimalAmount.ZERO,
                buyFeeAmountMinor = buyFee ?: 0L,
                sellFeeAmountMinor = sellFee ?: 0L,
                annualBenchmarkReturnRate = annualBenchmarkReturnRate ?: DecimalAmount.ZERO,
                holdingDays = holdingDays ?: 0,
            ),
            errors = emptyList(),
        )
    }

    private fun parsePositiveLongAmount(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): Long? {
        val parsed = parseRequiredLong(text, fieldName, errors) ?: return null
        if (parsed <= 0L) {
            errors += "$fieldName must be a positive whole number."
            return null
        }
        return parsed
    }

    private fun parseOptionalLongAmount(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): Long? {
        if (text.isBlank()) return 0L
        val parsed = parseRequiredLong(text, fieldName, errors) ?: return null
        if (parsed < 0L) {
            errors += "$fieldName must not be negative."
            return null
        }
        return parsed
    }

    private fun parseRequiredLong(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): Long? {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            errors += "$fieldName is required."
            return null
        }
        if (trimmed.startsWith("-")) {
            errors += "$fieldName must not be negative."
            return null
        }
        if (!trimmed.all { it.isDigit() }) {
            errors += "$fieldName must be a whole number."
            return null
        }
        return trimmed.toLongOrNull()
            ?: run {
                errors += "$fieldName is too large."
                null
            }
    }

    private fun parsePositiveInt(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): Int? {
        val parsed = parsePositiveLongAmount(text, fieldName, errors) ?: return null
        if (parsed > Int.MAX_VALUE) {
            errors += "$fieldName is too large."
            return null
        }
        return parsed.toInt()
    }

    private fun parsePositiveDecimalAmount(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): DecimalAmount? {
        val parsed = parseDecimalAmount(text, fieldName, errors) ?: return null
        if (!parsed.isPositive) {
            errors += "$fieldName must be a positive decimal number."
            return null
        }
        return parsed
    }

    private fun parsePercentToDecimalRate(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): DecimalAmount? {
        val percent = parseDecimalAmount(text, fieldName, errors) ?: return null
        if (percent.isNegative) {
            errors += "$fieldName must not be negative."
            return null
        }
        if (percent.isZero) return DecimalAmount.ZERO
        val rateScale = percent.scale + 2
        return DecimalAmount(
            unscaledValue = percent.unscaledValue,
            scale = rateScale,
        )
    }

    private fun parseDecimalAmount(
        text: String,
        fieldName: String,
        errors: MutableList<String>,
    ): DecimalAmount? {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            errors += "$fieldName is required."
            return null
        }
        if (trimmed.startsWith("-")) {
            errors += "$fieldName must not be negative."
            return null
        }
        if (trimmed.count { it == '.' } > 1) {
            errors += "$fieldName must be a valid decimal number."
            return null
        }

        val parts = trimmed.split('.')
        val wholePart = parts[0]
        val fractionalPart = parts.getOrNull(1).orEmpty()
        if (wholePart.isEmpty() && fractionalPart.isEmpty()) {
            errors += "$fieldName must be a valid decimal number."
            return null
        }
        if (wholePart.isNotEmpty() && !wholePart.all { it.isDigit() }) {
            errors += "$fieldName must be a valid decimal number."
            return null
        }
        if (fractionalPart.isNotEmpty() && !fractionalPart.all { it.isDigit() }) {
            errors += "$fieldName must be a valid decimal number."
            return null
        }

        val unscaledText = (wholePart.ifEmpty { "0" } + fractionalPart)
            .trimStart('0')
            .ifEmpty { "0" }
        val unscaled = unscaledText.toLongOrNull()
            ?: run {
                errors += "$fieldName is too large."
                return null
            }

        return DecimalAmount(
            unscaledValue = unscaled,
            scale = fractionalPart.length,
        )
    }

    private data class ParsedInput(
        val values: ParsedFormValues?,
        val errors: List<String>,
    )

    private data class ParsedFormValues(
        val buyAmountMinor: Long,
        val sellAmountMinor: Long,
        val quantity: DecimalAmount,
        val buyFeeAmountMinor: Long,
        val sellFeeAmountMinor: Long,
        val annualBenchmarkReturnRate: DecimalAmount,
        val holdingDays: Int,
    )
}
