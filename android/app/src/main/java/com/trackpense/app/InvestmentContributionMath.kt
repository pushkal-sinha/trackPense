package com.trackpense.app

/**
 * Shared, deterministic rules for associating contribution transactions with a holding.
 * A category/name match is deliberately insufficient: only the stable holding ID is safe.
 */
internal object InvestmentContributionMath {
    fun isLinkedContribution(
        holdingId: String,
        transactionInvestmentId: String?,
        transactionType: String
    ): Boolean =
        holdingId.isNotBlank() &&
            transactionType.equals("investment", ignoreCase = true) &&
            transactionInvestmentId == holdingId
}
