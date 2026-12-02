package dev.pots.account.adapter.in.rest;

import dev.pots.account.adapter.in.rest.AccountController.MoneyDto;
import dev.pots.account.application.port.in.RequestDepositUseCase;
import dev.pots.account.application.port.in.ViewDepositQuery;
import dev.pots.account.domain.Deposit;
import dev.pots.account.domain.DepositStatus;
import dev.pots.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RestController;

/** REST API for paying money into a pot. */
@RestController
@RequestMapping("/v1/pots/{potId}/deposits")
@Validated
public class DepositController {

    private final RequestDepositUseCase requestDeposit;
    private final ViewDepositQuery viewDeposit;

    /**
     * Creates the controller.
     *
     * @param requestDeposit use case that accepts deposits
     * @param viewDeposit query that reads deposits
     */
    public DepositController(RequestDepositUseCase requestDeposit, ViewDepositQuery viewDeposit) {
        this.requestDeposit = requestDeposit;
        this.viewDeposit = viewDeposit;
    }

    /**
     * Requests a deposit.
     *
     * <p>Answers 202 Accepted, not 201: the request is recorded, but the money only arrives
     * after the bank payment completes, which happens asynchronously.
     *
     * @param potId pot to fund
     * @param idempotencyKey client-generated key for safe retries
     * @param request amount to pay in
     * @return 202 with the deposit
     */
    @PostMapping
    public ResponseEntity<DepositResponse> request(
            @PathVariable UUID potId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        Money amount = Money.parse(request.amount().amount(), request.amount().currency());
        Deposit deposit = requestDeposit.requestDeposit(
                new RequestDepositUseCase.Command(potId, amount, idempotencyKey));
        return ResponseEntity.accepted().body(DepositResponse.from(deposit));
    }

    /**
     * Lists the deposits of a pot, for a history screen.
     *
     * @param potId pot to read
     * @return the deposits, newest first
     */
    @GetMapping
    public List<DepositResponse> list(@PathVariable UUID potId) {
        return viewDeposit.deposits(potId).stream().map(DepositResponse::from).toList();
    }

    /**
     * Returns a deposit, so a client can follow it from requested to settled or failed.
     *
     * @param potId pot the deposit belongs to
     * @param depositId deposit to read
     * @return the deposit
     */
    @GetMapping("/{depositId}")
    public DepositResponse get(@PathVariable UUID potId, @PathVariable UUID depositId) {
        return DepositResponse.from(viewDeposit.deposit(potId, depositId));
    }

    /**
     * Body of the deposit request.
     *
     * @param amount amount to pay in
     */
    public record DepositRequest(@NotNull @Valid MoneyDto amount) {
    }

    /**
     * A deposit as returned by the API.
     *
     * @param id deposit id
     * @param accountId account being funded
     * @param potId pot being funded
     * @param amount amount requested
     * @param taxYear tax year the contribution counts towards, for example {@code "2026/27"}
     * @param status life-cycle state
     */
    public record DepositResponse(
            UUID id, UUID accountId, UUID potId, MoneyDto amount, String taxYear, DepositStatus status) {

        static DepositResponse from(Deposit deposit) {
            return new DepositResponse(
                    deposit.id(), deposit.accountId(), deposit.potId(), MoneyDto.from(deposit.amount()),
                    deposit.taxYear().toString(), deposit.status());
        }
    }
}
