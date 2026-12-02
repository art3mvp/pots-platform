package dev.pots.portfolio.adapter.out.dynamodb;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

/** Creates the DynamoDB client. */
@Configuration
class DynamoConfiguration {

    /**
     * Builds the client.
     *
     * <p>With an endpoint override (LocalStack) it uses fixed dummy credentials, which
     * LocalStack accepts. Without one it uses the SDK's default credential chain, which on
     * Kubernetes picks up the pod's IAM role; no keys are ever configured for AWS.
     */
    @Bean
    DynamoDbClient dynamoDbClient(DynamoProperties properties) {
        DynamoDbClientBuilder builder = DynamoDbClient.builder().region(Region.of(properties.region()));
        if (properties.endpoint() != null) {
            builder.endpointOverride(properties.endpoint())
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")));
        }
        return builder.build();
    }
}
