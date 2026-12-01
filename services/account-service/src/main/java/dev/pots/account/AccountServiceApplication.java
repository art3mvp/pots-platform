package dev.pots.account;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the account service, which owns investment accounts (ISA, GIA) and their pots.
 *
 * <p>The service follows a hexagonal layout: {@code domain} holds pure business rules,
 * {@code application} holds use cases and ports, and {@code adapter} holds everything that
 * talks to the outside world (REST, database, Kafka).
 */
@SpringBootApplication
public class AccountServiceApplication {

    /**
     * Starts the service.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }
}
