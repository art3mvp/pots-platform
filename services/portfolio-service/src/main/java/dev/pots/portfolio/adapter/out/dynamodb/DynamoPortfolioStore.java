package dev.pots.portfolio.adapter.out.dynamodb;

import dev.pots.money.Money;
import dev.pots.portfolio.application.port.out.PortfolioStore;
import dev.pots.portfolio.domain.Holding;
import dev.pots.portfolio.domain.Portfolio;
import dev.pots.portfolio.domain.PortfolioChange;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.dynamodb.model.TimeToLiveSpecification;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * Stores portfolios in one DynamoDB table.
 *
 * <p><b>Table design.</b> The table is modelled around the one question the app asks, "what is
 * in this pot?", so that it is answered by a single {@code Query} on one partition:
 *
 * <pre>
 * pk             sk                     attributes
 * POT#&lt;potId&gt;    CASH#GBP               amountMinor
 * POT#&lt;potId&gt;    HOLDING#IE00B4L5Y983   quantity, lastPrice, currency
 * EVENT#&lt;id&gt;     -                      expiresAt      (marker: this event was applied)
 * </pre>
 *
 * <p><b>Exactly-once.</b> A change is written with {@code TransactWriteItems}: the event marker
 * is put on the condition that it does not exist yet, together with the updates. If the marker
 * is already there the whole transaction is cancelled, so a redelivered event changes nothing.
 * This is the DynamoDB counterpart of the {@code processed_event} table the SQL services use.
 *
 * <p><b>Updates are additions.</b> Balances change with {@code ADD}, which DynamoDB applies
 * atomically on the server. There is no read-modify-write in this class, so two events for the
 * same pot handled at the same time cannot overwrite each other.
 *
 * <p>Markers carry a time-to-live so DynamoDB deletes them after a week, by which time Kafka
 * will not redeliver the event any more.
 */
@Component
class DynamoPortfolioStore implements PortfolioStore {

    private static final Duration MARKER_TTL = Duration.ofDays(7);
    private static final String CASH = "CASH#";
    private static final String HOLDING = "HOLDING#";

    private final DynamoDbClient dynamo;
    private final DynamoProperties properties;

    DynamoPortfolioStore(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.properties = properties;
    }

    @Override
    public boolean applyOnce(String eventId, PortfolioChange change) {
        List<TransactWriteItem> writes = new ArrayList<>();
        writes.add(marker(eventId));
        switch (change) {
            case PortfolioChange.CashReceived received -> writes.add(addCash(received.potId(), received.amount()));
            case PortfolioChange.Trade trade -> {
                writes.add(addUnits(trade));
                writes.add(addCash(trade.potId(), trade.cashDelta()));
            }
        }
        try {
            dynamo.transactWriteItems(request -> request.transactItems(writes));
            return true;
        } catch (TransactionCanceledException e) {
            // The marker is the first item: if its condition failed, the event is a duplicate.
            if ("ConditionalCheckFailed".equals(e.cancellationReasons().get(0).code())) {
                return false;
            }
            throw e;
        }
    }

    @Override
    public Portfolio load(UUID potId) {
        List<Money> cash = new ArrayList<>();
        List<Holding> holdings = new ArrayList<>();
        // The paginator follows LastEvaluatedKey, in case a pot ever outgrows one page.
        dynamo.queryPaginator(request -> request
                        .tableName(properties.table())
                        .keyConditionExpression("pk = :pk")
                        .expressionAttributeValues(Map.of(":pk", text(potKey(potId))))
                        // The app wants what was just written, not a possibly stale replica.
                        .consistentRead(true))
                .items()
                .forEach(item -> {
                    String sortKey = item.get("sk").s();
                    if (sortKey.startsWith(CASH)) {
                        cash.add(Money.ofMinor(Long.parseLong(item.get("amountMinor").n()), sortKey.substring(CASH.length())));
                    } else if (sortKey.startsWith(HOLDING)) {
                        holdings.add(new Holding(
                                sortKey.substring(HOLDING.length()),
                                new BigDecimal(item.get("quantity").n()),
                                new BigDecimal(item.get("lastPrice").s()),
                                item.get("currency").s()));
                    }
                });
        return new Portfolio(potId, cash, holdings);
    }

    /** Creates the table for local runs and tests. On AWS the table is created by infrastructure code. */
    @PostConstruct
    void createTableIfConfigured() {
        if (!properties.createTable()) {
            return;
        }
        try {
            dynamo.createTable(request -> request
                    .tableName(properties.table())
                    .attributeDefinitions(
                            AttributeDefinition.builder().attributeName("pk").attributeType(ScalarAttributeType.S).build(),
                            AttributeDefinition.builder().attributeName("sk").attributeType(ScalarAttributeType.S).build())
                    .keySchema(
                            KeySchemaElement.builder().attributeName("pk").keyType(KeyType.HASH).build(),
                            KeySchemaElement.builder().attributeName("sk").keyType(KeyType.RANGE).build())
                    // On-demand: no capacity to plan for a workload that peaks once a day.
                    .billingMode(BillingMode.PAY_PER_REQUEST));
            dynamo.waiter().waitUntilTableExists(request -> request.tableName(properties.table()));
            dynamo.updateTimeToLive(request -> request
                    .tableName(properties.table())
                    .timeToLiveSpecification(TimeToLiveSpecification.builder()
                            .attributeName("expiresAt").enabled(true).build()));
        } catch (ResourceInUseException e) {
            // The table already exists.
        }
    }

    private TransactWriteItem marker(String eventId) {
        return TransactWriteItem.builder().put(Put.builder()
                .tableName(properties.table())
                .item(Map.of(
                        "pk", text("EVENT#" + eventId),
                        "sk", text("-"),
                        "expiresAt", number(Instant.now().plus(MARKER_TTL).getEpochSecond())))
                .conditionExpression("attribute_not_exists(pk)")
                .build()).build();
    }

    private TransactWriteItem addCash(UUID potId, Money delta) {
        return TransactWriteItem.builder().update(Update.builder()
                .tableName(properties.table())
                .key(Map.of("pk", text(potKey(potId)), "sk", text(CASH + delta.currency().getCurrencyCode())))
                .updateExpression("ADD amountMinor :delta")
                .expressionAttributeValues(Map.of(":delta", number(delta.minorUnits())))
                .build()).build();
    }

    private TransactWriteItem addUnits(PortfolioChange.Trade trade) {
        return TransactWriteItem.builder().update(Update.builder()
                .tableName(properties.table())
                .key(Map.of("pk", text(potKey(trade.potId())), "sk", text(HOLDING + trade.isin())))
                .updateExpression("ADD quantity :delta SET lastPrice = :price, currency = :currency")
                .expressionAttributeValues(Map.of(
                        ":delta", AttributeValue.builder().n(trade.unitsDelta().toPlainString()).build(),
                        ":price", text(trade.price().toPlainString()),
                        ":currency", text(trade.amount().currency().getCurrencyCode())))
                .build()).build();
    }

    private static String potKey(UUID potId) {
        return "POT#" + potId;
    }

    private static AttributeValue text(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AttributeValue number(long value) {
        return AttributeValue.builder().n(Long.toString(value)).build();
    }
}
