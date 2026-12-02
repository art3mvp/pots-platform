package dev.pots.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;
import org.junit.jupiter.api.Test;

/**
 * Starts the platform once and runs every Karate feature against it.
 *
 * <p>The scenarios only use the services' public HTTP APIs: they do what a client app and a
 * customer would do, and wait for the outcome the way a client would, by asking again.
 */
class EndToEndIT {

    @Test
    void allFeaturesPass() throws Exception {
        try (Platform platform = new Platform().start()) {
            Runner.Builder<?> runner = Runner.path("classpath:features")
                    .outputCucumberJson(false)
                    .reportDir("target/karate-reports");
            // karate-config.js reads these and hands them to every scenario.
            platform.urls().forEach(runner::systemProperty);

            Results results = runner.parallel(1);

            assertEquals(0, results.getFailCount(), results.getErrorMessages());
        }
    }
}
