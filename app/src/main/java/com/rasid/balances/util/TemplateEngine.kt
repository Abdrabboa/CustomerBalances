package com.rasid.balances.util

import com.rasid.balances.data.local.CustomerEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders customer message templates with context-aware Arabic debit/credit phrasing,
 * including two-sided debit/credit breakdowns when applicable.
 */
object TemplateEngine {

    val availablePlaceholders = listOf(
        "[اسم العميل]",
        "[اسم النشاط]",
        "[المبلغ]",
        "[العملة]",
        "[عليكم أو لكم]",
        "[عبارة الرصيد]",
        "[عليه]",
        "[له]",
        "[الصافي]",
        "[المتأخرات]",
        "[الذمة]",
        "[رقم الهاتف]",
        "[التاريخ]",
    )

    fun render(
        templateBody: String,
        customer: CustomerEntity,
        companyName: String,
    ): String {
        val dir = NormalizationUtils.directionOf(customer.balance)
        val oweOrOwedPronoun = when (dir) {
            BalanceDirection.DEBIT_ON_CUSTOMER -> "عليكم"
            BalanceDirection.CREDIT_TO_CUSTOMER -> "لكم"
            BalanceDirection.SETTLED -> "رصيدكم مسدّد بمبلغ"
        }
        val thirdPersonLabel = NormalizationUtils.directionLabel(customer.balance)
        val balancePhrase = when (dir) {
            BalanceDirection.DEBIT_ON_CUSTOMER -> "الرصيد المستحق عليكم"
            BalanceDirection.CREDIT_TO_CUSTOMER -> "الرصيد المستحق لكم"
            BalanceDirection.SETTLED -> "رصيدكم مسدّد حالياً"
        }
        val formattedBalance = NormalizationUtils.formatAbsAmount(customer.balance)
        val formattedDebit = NormalizationUtils.formatAbsAmount(customer.debitBalance)
        val formattedCredit = NormalizationUtils.formatAbsAmount(customer.creditBalance)
        val formattedNet = "$formattedBalance $thirdPersonLabel"
        val formattedArrears = NormalizationUtils.formatAbsAmount(customer.arrearsAmount)
        val formattedDebt = NormalizationUtils.formatAbsAmount(customer.currentDebtAmount)
        val dateStr = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
        val effectiveCompany = companyName.trim().ifEmpty { "إدارة الحسابات" }

        return templateBody
            .replace("[اسم العميل]", customer.name)
            .replace("[العميل]", customer.name)
            .replace("[اسم النشاط]", effectiveCompany)
            .replace("[النشاط]", effectiveCompany)
            .replace("[اسم الشركة]", effectiveCompany)
            .replace("[الشركة]", effectiveCompany)
            .replace("[المبلغ]", formattedBalance)
            .replace("[الرصيد]", formattedBalance)
            .replace("[الصافي]", formattedNet)
            .replace("[عليه]", formattedDebit)
            .replace("[له]", formattedCredit)
            .replace("[العملة]", customer.currency)
            .replace("[عليكم أو لكم]", oweOrOwedPronoun)
            .replace("[عليكم/لكم]", oweOrOwedPronoun)
            .replace("[عليك أو لك]", oweOrOwedPronoun)
            .replace("[عليه/له]", thirdPersonLabel)
            .replace("[الحالة]", thirdPersonLabel)
            .replace("[عبارة الرصيد]", balancePhrase)
            .replace("[المتأخرات]", formattedArrears)
            .replace("[الذمة]", formattedDebt)
            .replace("[رقم الهاتف]", customer.phone)
            .replace("[التاريخ]", dateStr)
    }
}
