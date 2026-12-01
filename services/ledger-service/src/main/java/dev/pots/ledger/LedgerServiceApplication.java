package dev.pots.ledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the ledger service: the single source of truth for money.
 *
 * <p>Every movement of cash is recorded here as a balanced double-entry journal. Other
 * services may cache or display balances, but only this service decides what they are.
 */
@SpringBootApplication
public class LedgerServiceApplication {

    /**
     * Starts the service.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(LedgerServiceApplication.class, args);
    }
}
