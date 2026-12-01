/**
 * Double-entry bookkeeping rules. Pure Java, no framework.
 *
 * <p>Vocabulary: a <em>ledger account</em> is a bucket of money (a pot's cash, the bank
 * account); a <em>posting</em> adds or removes an amount from one ledger account; a
 * <em>journal</em> is one business event made of postings that add up to zero. Because every
 * journal balances, money can only move between accounts, never appear or vanish.
 */
package dev.pots.ledger.domain;
