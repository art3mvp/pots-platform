# ADR-0009: Collect deposits with Open Banking payment initiation

Status: Accepted

## Context

Customers fund their pots from a bank account. The platform needs to know, reliably and soon,
that a specific deposit was paid, without handling card data or asking the customer to type a
reference into a bank transfer.

## Options considered

1. **Manual bank transfer with a reference.** No integration, but slow, error-prone, and
   matching payments to deposits is a reconciliation job.
2. **Card payment.** Familiar, but fees are high for large amounts and chargebacks are a risk.
3. **Open Banking payment initiation (PSD2).** The platform asks the bank to make one payment;
   the customer approves it in their own banking app (strong customer authentication); the bank
   reports the outcome.
4. **Direct Debit.** Good for regular contributions, slower to set up, and payments can be
   reversed for a long time.

## Decision

Option 3 for one-off deposits, in the ledger service:

1. Create a consent for the exact amount.
2. The customer authorises it at the bank.
3. Submit the payment against the consent.
4. The bank reports the outcome by webhook.

Rules that make it safe:

- Consent and payment requests carry an idempotency key derived from the deposit id.
- Webhooks are verified with HMAC-SHA256 over the raw body, compared in constant time.
- Webhooks are at least once and can arrive out of order. The payment is a state machine with
  guarded transitions, so a repeat does nothing and an early one is answered with 409 and sent
  again by the bank.
- A consent that is not authorised in time is expired and the deposit fails.

## Consequences

- The platform never sees the customer's bank credentials.
- The deposit is asynchronous; the saga in ADR-0004 carries it.
- The platform depends on the bank's availability at payment time. A consent that cannot be
  created is retried, then dead-lettered.
- A webhook can be lost for good. A periodic reconciliation that asks the bank for the status
  of payments stuck in `SUBMITTED` is needed before production. Not built yet.
- The bank is called while a database transaction is open, with short timeouts. Under load the
  call should move to a separate worker.
