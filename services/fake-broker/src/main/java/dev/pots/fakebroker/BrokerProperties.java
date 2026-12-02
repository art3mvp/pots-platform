package dev.pots.fakebroker;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the fake broker.
 *
 * @param port TCP port the FIX acceptor listens on
 * @param brokerCompId FIX name of this broker
 * @param clientCompId FIX name of the one client allowed to connect
 * @param currency ISO 4217 code of all prices
 * @param prices execution price per ISIN
 */
@ConfigurationProperties("fakebroker")
public record BrokerProperties(
        int port, String brokerCompId, String clientCompId, String currency, Map<String, BigDecimal> prices) {
}
