package dev.pots.ledger.adapter;

import dev.pots.ledger.application.port.out.BankGateway;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for tests that run the whole service against real MySQL and Kafka in Docker,
 * because the service's guarantees live in SQL constraints, transactions and redelivery.
 *
 * <p>The containers are started once and shared by every test class (they are static and never
 * stopped; Testcontainers removes them when the JVM exits). The bank is the one thing replaced
 * by a mock: tests decide what it answers and check what it was asked.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class IntegrationTest {

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        MYSQL.start();
        KAFKA.start();
    }

    @LocalServerPort
    int port;

    @MockitoBean
    BankGateway bank;
}
