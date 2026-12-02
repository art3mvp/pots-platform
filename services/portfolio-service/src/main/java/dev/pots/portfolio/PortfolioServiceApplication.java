package dev.pots.portfolio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the portfolio service.
 *
 * <p>This service owns no business decisions. It listens to what the ledger and the dealing
 * service announce and keeps, per pot, a ready-to-read picture of cash and holdings in
 * DynamoDB. That is the "query" half of CQRS: the app's home screen reads one partition here
 * instead of asking two services and joining the answers. The price is that the picture lags
 * the truth by the time an event takes to arrive (eventual consistency).
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class PortfolioServiceApplication {

    /**
     * Starts the service.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(PortfolioServiceApplication.class, args);
    }
}
