package com.trackpense.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InvestmentContributionMathTest {
    @Test
    fun linkedContributionIsIncluded() {
        assertTrue(InvestmentContributionMath.isLinkedContribution("holding-us", "holding-us", "investment"))
    }

    @Test
    fun unlinkedInitialPurchaseIsNotCountedAgain() {
        assertFalse(InvestmentContributionMath.isLinkedContribution("holding-test", null, "investment"))
    }

    @Test
    fun contributionForAnotherHoldingIsExcluded() {
        assertFalse(InvestmentContributionMath.isLinkedContribution("holding-test", "holding-us", "investment"))
    }

    @Test
    fun nonInvestmentTransactionIsExcluded() {
        assertFalse(InvestmentContributionMath.isLinkedContribution("holding-test", "holding-test", "expense"))
    }

    @Test
    fun investmentTypeMatchingIsCaseInsensitive() {
        assertTrue(InvestmentContributionMath.isLinkedContribution("holding-1", "holding-1", "Investment"))
    }

    @Test
    fun blankHoldingIdNeverMatches() {
        assertFalse(InvestmentContributionMath.isLinkedContribution("", "", "investment"))
    }
}
