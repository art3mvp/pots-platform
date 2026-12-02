package dev.pots.portfolio.adapter.out.dynamodb;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for DynamoDB.
 *
 * @param table name of the table
 * @param region AWS region
 * @param endpoint endpoint to use instead of the real AWS one (LocalStack); null on AWS
 * @param createTable whether to create the table at startup if it is missing; local use only
 */
@ConfigurationProperties("pots.dynamodb")
public record DynamoProperties(String table, String region, URI endpoint, boolean createTable) {
}
