package dev.pots.dealing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the dealing service.
 *
 * <p>Customers do not trade one by one. Orders are collected during the day; once a day, at the
 * dealing cut-off, all orders for the same instrument and side are added up into one bulk order
 * that goes to the broker over FIX. The broker's fill is then shared out to the customer
 * orders. Trading once and in bulk is cheaper, and every customer gets the same price.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DealingServiceApplication {

    /**
     * Starts the service.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(DealingServiceApplication.class, args);
    }
}
