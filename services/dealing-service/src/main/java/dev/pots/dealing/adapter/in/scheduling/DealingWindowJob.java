package dev.pots.dealing.adapter.in.scheduling;

import dev.pots.dealing.application.port.in.CloseDealingWindowUseCase;
import dev.pots.dealing.domain.DealingCalendar;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Closes the day's dealing window shortly after the cut-off, on London time.
 *
 * <p>Running it on several instances, or twice, is safe: orders are aggregated once, and a bulk
 * order sent twice is refused by the broker the second time.
 */
@Component
public class DealingWindowJob {

    private static final Logger log = LoggerFactory.getLogger(DealingWindowJob.class);

    private final CloseDealingWindowUseCase closeWindow;
    private final Clock clock;

    /**
     * Creates the job.
     *
     * @param closeWindow use case that closes a window
     * @param clock source of the current date
     */
    public DealingWindowJob(CloseDealingWindowUseCase closeWindow, Clock clock) {
        this.closeWindow = closeWindow;
        this.clock = clock;
    }

    /** Closes today's window. */
    @Scheduled(cron = "${pots.dealing.close-cron}", zone = "Europe/London")
    public void closeTodaysWindow() {
        LocalDate today = LocalDate.now(clock.withZone(DealingCalendar.ZONE));
        int sent = closeWindow.close(today);
        log.info("Closed the dealing window of {}: {} bulk orders sent", today, sent);
    }
}
