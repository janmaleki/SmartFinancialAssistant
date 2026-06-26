package com.gts.smartfinance.common.domain.calculator

import com.gts.smartfinance.common.domain.annotation.Summary
import com.gts.smartfinance.common.domain.model.AssetQuantity
import com.gts.smartfinance.common.domain.model.CurrencyCode
import com.gts.smartfinance.common.domain.model.DecimalAmount
import com.gts.smartfinance.common.domain.model.Fee
import com.gts.smartfinance.common.domain.model.FeeType
import com.gts.smartfinance.common.domain.model.InvestmentTransaction
import com.gts.smartfinance.common.domain.model.InvestmentTransactionType
import com.gts.smartfinance.common.domain.model.Money
import kotlinx.serialization.Serializable

private const val RETURN_RATE_SCALE = 6

@Summary("Input for calculating one gold-like buy trade and an optional matching sell trade.")
@Serializable
data class GoldTradeCalculationInput(
    @Summary("Buy transaction used as the acquisition side of the calculation.")
    val buyTransaction: InvestmentTransaction,
    @Summary("Optional sell transaction used as the exit side of the calculation.")
    val sellTransaction: InvestmentTransaction? = null,
)

@Summary("Calculator result for a gold-like trade calculation.")
@Serializable
sealed class GoldTradeCalculationResult {
    @Summary("Successful gold trade calculation with structured money and fee values.")
    @Serializable
    data class Success(
        val buy: TradeMoneySummary,
        val sell: TradeMoneySummary?,
        val allocatedBuyCost: Money?,
        val netProfitLoss: Money?,
        /**
         * Decimal return rate. For example, 0.10 means 10%, and -0.05 means -5%.
         */
        @Summary("Decimal return rate; 0.10 means 10%, and -0.05 means -5%.")
        val returnRate: DecimalAmount?,
        val assumptions: List<CalculationAssumption>,
        val warnings: List<CalculationWarning>,
    ) : GoldTradeCalculationResult()

    @Summary("Validation failure that prevents a deterministic calculation.")
    @Serializable
    data class ValidationFailure(
        val errors: List<CalculationValidationError>,
    ) : GoldTradeCalculationResult()
}

@Summary("Money summary for one buy or sell trade.")
@Serializable
data class TradeMoneySummary(
    val transactionId: String,
    val transactionType: InvestmentTransactionType,
    val tradedAsset: AssetQuantity,
    val grossSettlementMoney: Money,
    val feeBreakdown: FeeBreakdown,
    /**
     * Net money after fees. For BUY this is net buy cost; for SELL this is net sell proceeds.
     */
    @Summary("Net money after fees; for BUY this is net buy cost, for SELL this is net sell proceeds.")
    val netMoney: Money,
)

@Summary("Fee totals separated by fee charging method.")
@Serializable
data class FeeBreakdown(
    val moneyFees: Money,
    val percentageFees: Money,
    val totalMoneyFees: Money,
    val assetQuantityFees: List<AssetQuantity>,
)

@Summary("Documented assumption used by the calculator.")
@Serializable
data class CalculationAssumption(
    val code: CalculationAssumptionCode,
    val message: String,
)

@Serializable
enum class CalculationAssumptionCode {
    SETTLEMENT_MONEY_IS_GROSS,
    PERCENTAGE_FEES_APPLY_TO_SETTLEMENT_MONEY,
    PARTIAL_SELL_USES_PROPORTIONAL_BUY_COST,
}

@Summary("Non-fatal calculation warning.")
@Serializable
data class CalculationWarning(
    val code: CalculationWarningCode,
    val message: String,
)

@Serializable
enum class CalculationWarningCode {
    ASSET_QUANTITY_FEE_REPORTED_SEPARATELY,
    PERCENTAGE_FEE_ROUNDED_TO_MINOR_UNITS,
    PARTIAL_COST_BASIS_ROUNDED_TO_MINOR_UNITS,
    RETURN_RATE_ROUNDED,
}

@Summary("Validation error that blocks a calculation.")
@Serializable
data class CalculationValidationError(
    val code: CalculationValidationErrorCode,
    val message: String,
)

@Serializable
enum class CalculationValidationErrorCode {
    BUY_TRANSACTION_TYPE_REQUIRED,
    SELL_TRANSACTION_TYPE_REQUIRED,
    BUY_AND_SELL_ASSET_MISMATCH,
    BUY_AND_SELL_CURRENCY_MISMATCH,
    SELL_QUANTITY_EXCEEDS_BUY_QUANTITY,
    NON_POSITIVE_SETTLEMENT_MONEY,
    UNIT_PRICE_CURRENCY_MISMATCH,
    UNIT_PRICE_ASSET_MISMATCH,
    NON_POSITIVE_UNIT_PRICE_QUANTITY,
    FEE_CURRENCY_MISMATCH,
    NEGATIVE_MONEY_FEE,
    NEGATIVE_PERCENTAGE_FEE,
    NON_POSITIVE_ASSET_QUANTITY_FEE,
    UNSUPPORTED_DECIMAL_SCALE,
    ARITHMETIC_OVERFLOW,
}

object GoldTradeCalculator {

    fun calculate(input: GoldTradeCalculationInput): GoldTradeCalculationResult {
        val warnings = mutableListOf<CalculationWarning>()
        val errors = validateInput(input)
        if (errors.isNotEmpty()) {
            return GoldTradeCalculationResult.ValidationFailure(errors)
        }

        val buy = summarizeTransaction(input.buyTransaction, warnings)
            ?: return arithmeticFailure()
        val sellTransaction = input.sellTransaction
        val sell = sellTransaction?.let {
            summarizeTransaction(it, warnings) ?: return arithmeticFailure()
        }

        val allocatedBuyCost = sellTransaction?.let {
            allocateBuyCost(
                buyCost = buy.netMoney,
                buyQuantity = input.buyTransaction.tradedAsset.amount,
                sellQuantity = it.tradedAsset.amount,
                warnings = warnings,
            ) ?: return arithmeticFailure()
        }
        val netProfitLoss = if (sell != null && allocatedBuyCost != null) {
            subtract(sell.netMoney, allocatedBuyCost) ?: return arithmeticFailure()
        } else {
            null
        }
        val returnRate = if (netProfitLoss != null && allocatedBuyCost != null) {
            calculateReturnRate(netProfitLoss, allocatedBuyCost, warnings) ?: return arithmeticFailure()
        } else {
            null
        }

        return GoldTradeCalculationResult.Success(
            buy = buy,
            sell = sell,
            allocatedBuyCost = allocatedBuyCost,
            netProfitLoss = netProfitLoss,
            returnRate = returnRate,
            assumptions = assumptions(sellTransaction != null),
            warnings = warnings.distinct(),
        )
    }

    private fun validateInput(input: GoldTradeCalculationInput): List<CalculationValidationError> {
        val errors = mutableListOf<CalculationValidationError>()
        val buy = input.buyTransaction
        val sell = input.sellTransaction

        if (buy.transactionType != InvestmentTransactionType.BUY) {
            errors += error(
                CalculationValidationErrorCode.BUY_TRANSACTION_TYPE_REQUIRED,
                "buyTransaction must have transactionType BUY",
            )
        }
        if (sell != null && sell.transactionType != InvestmentTransactionType.SELL) {
            errors += error(
                CalculationValidationErrorCode.SELL_TRANSACTION_TYPE_REQUIRED,
                "sellTransaction must have transactionType SELL",
            )
        }
        if (sell != null && buy.tradedAsset.assetId != sell.tradedAsset.assetId) {
            errors += error(
                CalculationValidationErrorCode.BUY_AND_SELL_ASSET_MISMATCH,
                "buy and sell traded asset ids must match",
            )
        }
        if (sell != null && buy.settlementMoney.currency != sell.settlementMoney.currency) {
            errors += error(
                CalculationValidationErrorCode.BUY_AND_SELL_CURRENCY_MISMATCH,
                "buy and sell settlement currencies must match",
            )
        }
        if (sell != null) {
            when (compareDecimal(sell.tradedAsset.amount, buy.tradedAsset.amount)) {
                1 -> errors += error(
                    CalculationValidationErrorCode.SELL_QUANTITY_EXCEEDS_BUY_QUANTITY,
                    "sell quantity must not exceed buy quantity",
                )
                null -> errors += error(
                    CalculationValidationErrorCode.UNSUPPORTED_DECIMAL_SCALE,
                    "quantity scales are too large to compare safely",
                )
            }
        }

        errors += validateTransactionMoneyFields(buy)
        errors += validateFees(buy)
        if (sell != null) {
            errors += validateTransactionMoneyFields(sell)
            errors += validateFees(sell)
        }
        return errors
    }

    private fun validateTransactionMoneyFields(
        transaction: InvestmentTransaction,
    ): List<CalculationValidationError> {
        val errors = mutableListOf<CalculationValidationError>()

        if (transaction.settlementMoney.amountMinor <= 0L) {
            errors += error(
                CalculationValidationErrorCode.NON_POSITIVE_SETTLEMENT_MONEY,
                "settlementMoney amount must be positive",
            )
        }
        if (transaction.unitPrice.money.currency != transaction.settlementMoney.currency) {
            errors += error(
                CalculationValidationErrorCode.UNIT_PRICE_CURRENCY_MISMATCH,
                "unitPrice money currency must match settlementMoney currency",
            )
        }
        if (transaction.unitPrice.perAsset.assetId != transaction.tradedAsset.assetId) {
            errors += error(
                CalculationValidationErrorCode.UNIT_PRICE_ASSET_MISMATCH,
                "unitPrice perAsset assetId must match tradedAsset assetId",
            )
        }
        if (!transaction.unitPrice.perAsset.amount.isPositive) {
            errors += error(
                CalculationValidationErrorCode.NON_POSITIVE_UNIT_PRICE_QUANTITY,
                "unitPrice perAsset amount must be positive",
            )
        }

        return errors
    }

    private fun validateFees(transaction: InvestmentTransaction): List<CalculationValidationError> {
        return transaction.fees.mapNotNull { fee ->
            when (fee.type) {
                FeeType.MONEY -> validateMoneyFee(fee, transaction.settlementMoney.currency)
                FeeType.PERCENTAGE -> validatePercentageFee(fee)
                FeeType.ASSET_QUANTITY -> validateAssetQuantityFee(fee)
            }
        }
    }

    private fun validateMoneyFee(
        fee: Fee,
        settlementCurrency: CurrencyCode,
    ): CalculationValidationError? {
        val moneyAmount = fee.moneyAmount ?: return null
        return when {
            moneyAmount.currency != settlementCurrency -> error(
                CalculationValidationErrorCode.FEE_CURRENCY_MISMATCH,
                "money fees must use the transaction settlement currency",
            )
            moneyAmount.amountMinor < 0L -> error(
                CalculationValidationErrorCode.NEGATIVE_MONEY_FEE,
                "money fees must not be negative",
            )
            else -> null
        }
    }

    private fun validatePercentageFee(fee: Fee): CalculationValidationError? {
        val percentageRate = fee.percentageRate ?: return null
        return if (percentageRate.isNegative) {
            error(
                CalculationValidationErrorCode.NEGATIVE_PERCENTAGE_FEE,
                "percentage fees must not be negative",
            )
        } else {
            null
        }
    }

    private fun validateAssetQuantityFee(fee: Fee): CalculationValidationError? {
        val chargedAssetQuantity = fee.chargedAssetQuantity ?: return null
        return if (!chargedAssetQuantity.amount.isPositive) {
            error(
                CalculationValidationErrorCode.NON_POSITIVE_ASSET_QUANTITY_FEE,
                "asset quantity fees must be positive",
            )
        } else {
            null
        }
    }

    private fun summarizeTransaction(
        transaction: InvestmentTransaction,
        warnings: MutableList<CalculationWarning>,
    ): TradeMoneySummary? {
        val feeBreakdown = calculateFees(transaction, warnings) ?: return null
        val netMoney = when (transaction.transactionType) {
            InvestmentTransactionType.BUY -> add(transaction.settlementMoney, feeBreakdown.totalMoneyFees)
            InvestmentTransactionType.SELL -> subtract(transaction.settlementMoney, feeBreakdown.totalMoneyFees)
        } ?: return null

        return TradeMoneySummary(
            transactionId = transaction.id,
            transactionType = transaction.transactionType,
            tradedAsset = transaction.tradedAsset,
            grossSettlementMoney = transaction.settlementMoney,
            feeBreakdown = feeBreakdown,
            netMoney = netMoney,
        )
    }

    private fun calculateFees(
        transaction: InvestmentTransaction,
        warnings: MutableList<CalculationWarning>,
    ): FeeBreakdown? {
        val currency = transaction.settlementMoney.currency
        var moneyFeeMinor = 0L
        var percentageFeeMinor = 0L
        val assetQuantityFees = mutableListOf<AssetQuantity>()

        for (fee in transaction.fees) {
            when (fee.type) {
                FeeType.MONEY -> {
                    moneyFeeMinor = addMinor(moneyFeeMinor, fee.moneyAmount?.amountMinor ?: 0L) ?: return null
                }
                FeeType.PERCENTAGE -> {
                    val feeAmount = applyPercentageFee(transaction.settlementMoney, fee.percentageRate, warnings)
                        ?: return null
                    percentageFeeMinor = addMinor(percentageFeeMinor, feeAmount.amountMinor) ?: return null
                }
                FeeType.ASSET_QUANTITY -> {
                    fee.chargedAssetQuantity?.let(assetQuantityFees::add)
                    warnings += warning(
                        CalculationWarningCode.ASSET_QUANTITY_FEE_REPORTED_SEPARATELY,
                        "asset quantity fees are reported separately and are not converted into money",
                    )
                }
            }
        }

        val totalMoneyFeeMinor = addMinor(moneyFeeMinor, percentageFeeMinor) ?: return null
        return FeeBreakdown(
            moneyFees = Money(moneyFeeMinor, currency),
            percentageFees = Money(percentageFeeMinor, currency),
            totalMoneyFees = Money(totalMoneyFeeMinor, currency),
            assetQuantityFees = assetQuantityFees,
        )
    }

    private fun applyPercentageFee(
        settlementMoney: Money,
        percentageRate: DecimalAmount?,
        warnings: MutableList<CalculationWarning>,
    ): Money? {
        val rate = percentageRate ?: return Money(0L, settlementMoney.currency)
        val divisor = powerOfTen(rate.scale) ?: return null
        val product = multiplyMinor(settlementMoney.amountMinor, rate.unscaledValue) ?: return null
        val feeMinor = product / divisor
        if (product % divisor != 0L) {
            warnings += warning(
                CalculationWarningCode.PERCENTAGE_FEE_ROUNDED_TO_MINOR_UNITS,
                "percentage fee was truncated to whole minor currency units",
            )
        }
        return Money(feeMinor, settlementMoney.currency)
    }

    private fun allocateBuyCost(
        buyCost: Money,
        buyQuantity: DecimalAmount,
        sellQuantity: DecimalAmount,
        warnings: MutableList<CalculationWarning>,
    ): Money? {
        val buyScaleFactor = powerOfTen(buyQuantity.scale) ?: return null
        val sellScaleFactor = powerOfTen(sellQuantity.scale) ?: return null
        val numeratorStep = multiplyMinor(buyCost.amountMinor, sellQuantity.unscaledValue) ?: return null
        val numerator = multiplyMinor(numeratorStep, buyScaleFactor) ?: return null
        val denominator = multiplyMinor(buyQuantity.unscaledValue, sellScaleFactor) ?: return null
        if (denominator == 0L) return null

        val allocatedMinor = numerator / denominator
        if (numerator % denominator != 0L) {
            warnings += warning(
                CalculationWarningCode.PARTIAL_COST_BASIS_ROUNDED_TO_MINOR_UNITS,
                "partial sell cost basis was truncated to whole minor currency units",
            )
        }
        return Money(allocatedMinor, buyCost.currency)
    }

    private fun calculateReturnRate(
        netProfitLoss: Money,
        allocatedBuyCost: Money,
        warnings: MutableList<CalculationWarning>,
    ): DecimalAmount? {
        if (allocatedBuyCost.amountMinor == 0L) return null
        val scaleFactor = powerOfTen(RETURN_RATE_SCALE) ?: return null
        val numerator = multiplyMinor(netProfitLoss.amountMinor, scaleFactor) ?: return null
        val unscaledRate = numerator / allocatedBuyCost.amountMinor
        if (numerator % allocatedBuyCost.amountMinor != 0L) {
            warnings += warning(
                CalculationWarningCode.RETURN_RATE_ROUNDED,
                "return rate was truncated to the configured decimal scale",
            )
        }
        return DecimalAmount(unscaledRate, RETURN_RATE_SCALE)
    }

    private fun assumptions(hasSell: Boolean): List<CalculationAssumption> {
        val assumptions = mutableListOf(
            CalculationAssumption(
                CalculationAssumptionCode.SETTLEMENT_MONEY_IS_GROSS,
                "settlementMoney is treated as the gross amount before aggregating extra fees",
            ),
            CalculationAssumption(
                CalculationAssumptionCode.PERCENTAGE_FEES_APPLY_TO_SETTLEMENT_MONEY,
                "percentage fees are applied to settlementMoney",
            ),
        )
        if (hasSell) {
            assumptions += CalculationAssumption(
                CalculationAssumptionCode.PARTIAL_SELL_USES_PROPORTIONAL_BUY_COST,
                "partial sell profit/loss uses proportional net buy cost as cost basis",
            )
        }
        return assumptions
    }

    private fun compareDecimal(left: DecimalAmount, right: DecimalAmount): Int? {
        if (left.scale == right.scale) return left.unscaledValue.compareTo(right.unscaledValue)

        val leftScaleFactor = powerOfTen(right.scale) ?: return null
        val rightScaleFactor = powerOfTen(left.scale) ?: return null
        val leftScaled = multiplyMinor(left.unscaledValue, leftScaleFactor)
            ?: return null
        val rightScaled = multiplyMinor(right.unscaledValue, rightScaleFactor)
            ?: return null
        return leftScaled.compareTo(rightScaled)
    }

    private fun add(first: Money, second: Money): Money? {
        if (first.currency != second.currency) return null
        return addMinor(first.amountMinor, second.amountMinor)?.let { Money(it, first.currency) }
    }

    private fun subtract(first: Money, second: Money): Money? {
        if (first.currency != second.currency) return null
        if (second.amountMinor == Long.MIN_VALUE) return null
        return addMinor(first.amountMinor, -second.amountMinor)?.let { Money(it, first.currency) }
    }

    private fun addMinor(first: Long, second: Long): Long? {
        if (second > 0L && first > Long.MAX_VALUE - second) return null
        if (second < 0L && first < Long.MIN_VALUE - second) return null
        return first + second
    }

    private fun multiplyMinor(first: Long, second: Long): Long? {
        if (first == 0L || second == 0L) return 0L
        if (first == Long.MIN_VALUE && second == -1L) return null
        if (second == Long.MIN_VALUE && first == -1L) return null
        val result = first * second
        return if (result / second == first) result else null
    }

    private fun powerOfTen(scale: Int): Long? {
        var value = 1L
        repeat(scale) {
            value = multiplyMinor(value, 10L) ?: return null
        }
        return value
    }

    private fun arithmeticFailure(): GoldTradeCalculationResult.ValidationFailure {
        return GoldTradeCalculationResult.ValidationFailure(
            errors = listOf(
                error(
                    CalculationValidationErrorCode.ARITHMETIC_OVERFLOW,
                    "calculation overflowed supported Long minor-unit arithmetic",
                ),
            ),
        )
    }

    private fun error(
        code: CalculationValidationErrorCode,
        message: String,
    ): CalculationValidationError = CalculationValidationError(code, message)

    private fun warning(
        code: CalculationWarningCode,
        message: String,
    ): CalculationWarning = CalculationWarning(code, message)
}
