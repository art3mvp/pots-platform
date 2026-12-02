package dev.pots.fakebroker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the fake broker. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FakeBrokerApplication {

    /**
     * Starts the fake broker.
     *
     * @param args command line arguments, passed through to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(FakeBrokerApplication.class, args);
    }
}
