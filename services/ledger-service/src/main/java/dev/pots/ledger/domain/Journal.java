package dev.pots.ledger.domain;

import dev.pots.money.Money;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One business event recorded in the ledger, as a set of postings that add up to zero.
 *
 * <p>The constructor refuses an unbalanced journal, so an invalid one cannot exist anywhere in
 * the code, let alone reach the database.
 *
 * @param id unique id of the journal
 * @param type business event
 * @param idempotencyKey key that identifies the event; posting the same key twice has no effect
 * @param postings the lines, at least two
 */
public record Journal(UUID id, JournalType type, String idempotencyKey, List<Posting> postings) {

    /**
     * Validates the journal.
     *
     * @throws UnbalancedJournalException if the postings of any currency do not sum to zero
     * @throws IllegalArgumentException if there are fewer than two postings or the key is blank
     */
    public Journal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        postings = List.copyOf(postings);
        if (idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("A journal needs an idempotency key");
        }
        if (postings.size() < 2) {
            throw new IllegalArgumentException("A journal needs at least two postings");
        }
        Map<Currency, Long> totals = new HashMap<>();
        for (Posting posting : postings) {
            totals.merge(posting.amount().currency(), posting.amount().minorUnits(), Math::addExact);
        }
        totals.forEach((currency, total) -> {
            if (total != 0) {
                throw new UnbalancedJournalException(currency, total);
            }
        });
    }

    /**
     * Builds the journal for a deposit: the pot's cash goes up and the bank clearing account
     * goes down by the same amount.
     *
     * @param depositId id of the deposit; also makes the journal idempotent per deposit
     * @param potId pot that receives the money
     * @param amount positive amount received
     * @return the balanced journal
     * @throws IllegalArgumentException if the amount is not positive
     */
    public static Journal deposit(UUID depositId, UUID potId, Money amount) {
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("Deposit amount must be positive");
        }
        return new Journal(UUID.randomUUID(), JournalType.DEPOSIT, "deposit:" + depositId, List.of(
                new Posting(LedgerAccountRef.potCash(potId, amount.currency()), amount),
                new Posting(LedgerAccountRef.bankClearing(amount.currency()), amount.negate())));
    }

    /**
     * Builds the journal that undoes this one: the same postings with opposite signs.
     *
     * @return the reversing journal
     */
    public Journal reversal() {
        List<Posting> reversed = postings.stream()
                .map(posting -> new Posting(posting.account(), posting.amount().negate()))
                .toList();
        return new Journal(UUID.randomUUID(), JournalType.REVERSAL, "reversal:" + id, reversed);
    }
}
