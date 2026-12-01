package dev.pots.kafka;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Sends the rows of the {@code outbox} table to Kafka, oldest first.
 *
 * <p>How it stays correct:
 *
 * <ul>
 *   <li>A row is marked as published only after Kafka acknowledged it. If the relay crashes
 *       in between, the row is sent again on the next run: delivery is <em>at least once</em>,
 *       which is why consumers must be idempotent.
 *   <li>Rows are locked with {@code FOR UPDATE SKIP LOCKED}, so several instances of a service
 *       can run the relay without sending the same row at the same time.
 *   <li>A failed send stops the batch, so later events of the same key are never published
 *       ahead of an earlier one.
 * </ul>
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final JdbcClient jdbc;
    private final KafkaOperations<String, String> kafka;
    private final TransactionOperations transaction;

    /**
     * Creates the relay.
     *
     * @param jdbc database access of the service
     * @param kafka Kafka producer
     * @param transaction runs each batch in one database transaction
     */
    public OutboxRelay(JdbcClient jdbc, KafkaOperations<String, String> kafka, TransactionOperations transaction) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = transaction;
    }

    /**
     * Publishes one batch of pending events. Runs on a fixed delay (default 500 ms, property
     * {@code pots.outbox.poll-interval}).
     *
     * @return number of events published
     */
    @Scheduled(fixedDelayString = "${pots.outbox.poll-interval:500ms}")
    public int publishPending() {
        Integer published = transaction.execute(status -> {
            List<Row> rows = jdbc.sql("""
                    SELECT seq, event_id, topic, message_key, event_type, payload
                    FROM outbox WHERE published_at IS NULL
                    ORDER BY seq LIMIT :limit FOR UPDATE SKIP LOCKED
                    """)
                    .param("limit", BATCH_SIZE)
                    .query(OutboxRelay::toRow)
                    .list();
            int sent = 0;
            for (Row row : rows) {
                if (!send(row)) {
                    break;
                }
                jdbc.sql("UPDATE outbox SET published_at = CURRENT_TIMESTAMP(6) WHERE seq = :seq")
                        .param("seq", row.seq())
                        .update();
                sent++;
            }
            return sent;
        });
        return published == null ? 0 : published;
    }

    private boolean send(Row row) {
        ProducerRecord<String, String> record = new ProducerRecord<>(row.topic(), row.key(), row.payload());
        record.headers().add(EventHeaders.EVENT_ID, row.eventId().getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.EVENT_TYPE, row.eventType().getBytes(StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException e) {
            log.warn("Could not publish outbox event {} to {}; will retry", row.eventId(), row.topic(), e);
            return false;
        }
    }

    private static Row toRow(ResultSet rs, int rowNumber) throws SQLException {
        return new Row(
                rs.getLong("seq"),
                rs.getString("event_id"),
                rs.getString("topic"),
                rs.getString("message_key"),
                rs.getString("event_type"),
                rs.getString("payload"));
    }

    private record Row(long seq, String eventId, String topic, String key, String eventType, String payload) {
    }
}
