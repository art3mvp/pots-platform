package dev.pots.account.domain;

/**
 * The risk level a customer picks for a pot. Each style maps to a model portfolio (a fixed mix
 * of ETFs) that the dealing service uses when investing the pot's cash.
 */
public enum InvestmentStyle {
    /** Mostly bonds, for short-term goals. */
    CAUTIOUS,
    /** An even mix of shares and bonds. */
    BALANCED,
    /** Mostly shares, for long-term goals. */
    ADVENTUROUS
}
