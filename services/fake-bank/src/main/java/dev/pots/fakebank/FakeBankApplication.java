package dev.pots.fakebank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the fake bank. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FakeBankApplication {

    /**
     * Starts the fake bank.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(FakeBankApplication.class, args);
    }
}
