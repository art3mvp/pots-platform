package dev.pots.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the API gateway.
 *
 * <p>Client apps talk to this one address instead of knowing where each service lives. The
 * gateway holds no business logic: it matches the path of a request against the routes in
 * {@code application.yml} and forwards the request, unchanged, to the service that owns that
 * path. Paths that are not listed there, such as the bank webhook or closing a dealing window,
 * are not reachable from outside.
 */
@SpringBootApplication
public class ApiGatewayApplication {

    /**
     * Starts the gateway.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
