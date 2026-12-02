package dev.pots.account.adapter.in.rest;

import dev.pots.account.application.port.in.CreatePotUseCase;
import dev.pots.account.application.port.in.OpenAccountUseCase;
import dev.pots.account.application.port.in.ViewAccountQuery;
import dev.pots.account.domain.Account;
import dev.pots.account.domain.AccountType;
import dev.pots.account.domain.InvestmentStyle;
import dev.pots.account.domain.Pot;
import dev.pots.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for accounts and pots.
 *
 * <p>Every {@code POST} requires an {@code Idempotency-Key} header. Sending the same key again
 * returns the resource created the first time, so clients can retry safely after a timeout.
 */
@RestController
@RequestMapping("/v1/accounts")
@Validated
public class AccountController {

    private final OpenAccountUseCase openAccount;
    private final CreatePotUseCase createPot;
    private final ViewAccountQuery viewAccount;

    /**
     * Creates the controller.
     *
     * @param openAccount use case that opens accounts
     * @param createPot use case that creates pots
     * @param viewAccount query that reads accounts and pots
     */
    public AccountController(
            OpenAccountUseCase openAccount, CreatePotUseCase createPot, ViewAccountQuery viewAccount) {
        this.openAccount = openAccount;
        this.createPot = createPot;
        this.viewAccount = viewAccount;
    }

    /**
     * Opens an account.
     *
     * @param idempotencyKey client-generated key for safe retries
     * @param request account details
     * @return 201 with the account and its location
     */
    @PostMapping
    public ResponseEntity<AccountResponse> open(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String idempotencyKey,
            @Valid @RequestBody OpenAccountRequest request) {
        Account account = openAccount.openAccount(new OpenAccountUseCase.Command(
                request.customerId(), request.type(), request.currency(), idempotencyKey));
        return ResponseEntity.created(URI.create("/v1/accounts/" + account.id()))
                .body(AccountResponse.from(account));
    }

    /**
     * Lists the accounts of a customer, so a client that only remembers the customer can find
     * its accounts again.
     *
     * @param customerId owner of the accounts
     * @return the accounts, oldest first; an empty list if the customer has none
     */
    @GetMapping
    public List<AccountResponse> list(@RequestParam UUID customerId) {
        return viewAccount.listAccounts(customerId).stream().map(AccountResponse::from).toList();
    }

    /**
     * Reads an account.
     *
     * @param accountId id of the account
     * @return the account
     */
    @GetMapping("/{accountId}")
    public AccountResponse get(@PathVariable UUID accountId) {
        return AccountResponse.from(viewAccount.getAccount(accountId));
    }

    /**
     * Creates a pot in an account.
     *
     * @param accountId account that will hold the pot
     * @param idempotencyKey client-generated key for safe retries
     * @param request pot details
     * @return 201 with the pot
     */
    @PostMapping("/{accountId}/pots")
    public ResponseEntity<PotResponse> createPot(
            @PathVariable UUID accountId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String idempotencyKey,
            @Valid @RequestBody CreatePotRequest request) {
        Money goal = Money.parse(request.goal().amount(), request.goal().currency());
        Pot pot = createPot.createPot(
                new CreatePotUseCase.Command(accountId, request.name(), goal, request.style(), idempotencyKey));
        return ResponseEntity.created(URI.create("/v1/accounts/" + accountId + "/pots/" + pot.id()))
                .body(PotResponse.from(pot));
    }

    /**
     * Lists the pots of an account.
     *
     * @param accountId id of the account
     * @return the pots, oldest first
     */
    @GetMapping("/{accountId}/pots")
    public List<PotResponse> listPots(@PathVariable UUID accountId) {
        return viewAccount.listPots(accountId).stream().map(PotResponse::from).toList();
    }

    /**
     * Body of the open-account request.
     *
     * @param customerId owner of the account
     * @param type tax wrapper
     * @param currency ISO 4217 code
     */
    public record OpenAccountRequest(
            @NotNull UUID customerId,
            @NotNull AccountType type,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    /**
     * Body of the create-pot request.
     *
     * @param name label for the pot
     * @param goal target amount
     * @param style risk level
     */
    public record CreatePotRequest(
            @NotBlank @Size(max = Pot.MAX_NAME_LENGTH) String name,
            @NotNull @Valid MoneyDto goal,
            @NotNull InvestmentStyle style) {
    }

    /**
     * Money on the wire: a decimal string plus a currency, never a JSON number, so no client
     * can round it through a floating point type.
     *
     * @param amount decimal amount in major units, for example {@code "500.00"}
     * @param currency ISO 4217 code
     */
    public record MoneyDto(
            @NotNull @Pattern(regexp = "\\d{1,15}(\\.\\d{1,3})?") String amount,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {

        /**
         * Converts a domain amount to its wire form.
         *
         * @param money amount to convert
         * @return the wire form
         */
        public static MoneyDto from(Money money) {
            return new MoneyDto(money.toDecimal().toPlainString(), money.currency().getCurrencyCode());
        }
    }

    /**
     * An account as returned by the API.
     *
     * @param id account id
     * @param customerId owner
     * @param type tax wrapper
     * @param currency ISO 4217 code
     */
    public record AccountResponse(UUID id, UUID customerId, AccountType type, String currency) {

        static AccountResponse from(Account account) {
            return new AccountResponse(
                    account.id(), account.customerId(), account.type(), account.currency().getCurrencyCode());
        }
    }

    /**
     * A pot as returned by the API.
     *
     * @param id pot id
     * @param accountId owning account
     * @param name label
     * @param goal target amount
     * @param style risk level
     */
    public record PotResponse(UUID id, UUID accountId, String name, MoneyDto goal, InvestmentStyle style) {

        static PotResponse from(Pot pot) {
            return new PotResponse(pot.id(), pot.accountId(), pot.name(), MoneyDto.from(pot.goal()), pot.style());
        }
    }
}
