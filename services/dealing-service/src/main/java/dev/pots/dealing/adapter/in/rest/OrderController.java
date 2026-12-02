package dev.pots.dealing.adapter.in.rest;

import dev.pots.dealing.application.port.in.PlaceOrderUseCase;
import dev.pots.dealing.application.port.in.ViewOrderQuery;
import dev.pots.dealing.domain.Order;
import dev.pots.dealing.domain.OrderStatus;
import dev.pots.dealing.domain.Side;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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

/** REST API for customer orders. */
@RestController
@RequestMapping("/v1/orders")
@Validated
public class OrderController {

    private final PlaceOrderUseCase placeOrder;
    private final ViewOrderQuery viewOrder;

    /**
     * Creates the controller.
     *
     * @param placeOrder use case that accepts orders
     * @param viewOrder query that reads orders
     */
    public OrderController(PlaceOrderUseCase placeOrder, ViewOrderQuery viewOrder) {
        this.placeOrder = placeOrder;
        this.viewOrder = viewOrder;
    }

    /**
     * Accepts an order for the next dealing window. The answer is 202 because the order is
     * taken, not executed; the response says which window will execute it.
     *
     * @param idempotencyKey repeating the request with the same key returns the same order
     * @param request what to trade
     * @return the accepted order
     */
    @PostMapping
    public ResponseEntity<OrderResponse> place(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String idempotencyKey,
            @Valid @RequestBody OrderRequest request) {
        Order order = placeOrder.place(new PlaceOrderUseCase.Command(
                request.potId(), request.isin(), request.side(), new BigDecimal(request.quantity()), idempotencyKey));
        return ResponseEntity.accepted().body(OrderResponse.from(order));
    }

    /**
     * Lists the orders of a pot, for a history screen. The dealing service does not own pots,
     * so an unknown pot simply has no orders.
     *
     * @param potId pot to read
     * @return the orders, newest first
     */
    @GetMapping
    public List<OrderResponse> list(@RequestParam UUID potId) {
        return viewOrder.orders(potId).stream().map(OrderResponse::from).toList();
    }

    /**
     * Returns an order.
     *
     * @param orderId order to read
     * @return the order
     */
    @GetMapping("/{orderId}")
    public OrderResponse order(@PathVariable UUID orderId) {
        return OrderResponse.from(viewOrder.order(orderId));
    }

    /**
     * Body of an order request.
     *
     * @param potId pot the order is for
     * @param isin instrument
     * @param side buy or sell
     * @param quantity number of units, as a decimal string
     */
    public record OrderRequest(@NotNull UUID potId, @NotBlank String isin, @NotNull Side side, @NotBlank String quantity) {
    }

    /**
     * An order as returned by the API.
     *
     * @param id order id
     * @param potId pot the order is for
     * @param isin instrument
     * @param side buy or sell
     * @param quantity number of units, as a decimal string
     * @param dealingDate window that executes the order
     * @param status current status
     */
    public record OrderResponse(
            UUID id, UUID potId, String isin, Side side, String quantity, LocalDate dealingDate, OrderStatus status) {

        static OrderResponse from(Order order) {
            return new OrderResponse(order.id(), order.potId(), order.isin(), order.side(),
                    order.quantity().stripTrailingZeros().toPlainString(), order.dealingDate(), order.status());
        }
    }
}
