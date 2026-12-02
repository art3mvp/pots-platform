package dev.pots.dealing.adapter.in.rest;

import dev.pots.dealing.application.port.in.CloseDealingWindowUseCase;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations endpoint to close a dealing window by hand: for demos, end-to-end tests, and to
 * repeat a close after the broker connection was down. The scheduled job does the same thing
 * every working day.
 */
@RestController
@RequestMapping("/v1/dealing-windows")
public class DealingWindowController {

    private final CloseDealingWindowUseCase closeWindow;

    /**
     * Creates the controller.
     *
     * @param closeWindow use case that closes a window
     */
    public DealingWindowController(CloseDealingWindowUseCase closeWindow) {
        this.closeWindow = closeWindow;
    }

    /**
     * Closes the window of a dealing date.
     *
     * @param dealingDate window to close, as an ISO date
     * @return how many bulk orders this call sent
     */
    @PostMapping("/{dealingDate}/close")
    public CloseResponse close(@PathVariable LocalDate dealingDate) {
        return new CloseResponse(dealingDate, closeWindow.close(dealingDate));
    }

    /**
     * Result of closing a window.
     *
     * @param dealingDate window that was closed
     * @param bulkOrdersSent bulk orders sent to the broker by this call
     */
    public record CloseResponse(LocalDate dealingDate, int bulkOrdersSent) {
    }
}
