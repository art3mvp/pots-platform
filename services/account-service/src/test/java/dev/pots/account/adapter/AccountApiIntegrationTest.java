package dev.pots.account.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Calls the running service over HTTP, so the SQL, the Flyway migration and the JSON mapping
 * are all exercised.
 */
class AccountApiIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Test
    void opensAnAccountAndCreatesAPot() {
        UUID customerId = UUID.randomUUID();
        Map<String, Object> account = post("/v1/accounts", "open-1",
                Map.of("customerId", customerId, "type", "ISA", "currency", "GBP")).getBody();

        ResponseEntity<Map<String, Object>> pot = post("/v1/accounts/" + account.get("id") + "/pots", "pot-1",
                Map.of("name", "House deposit", "style", "CAUTIOUS",
                        "goal", Map.of("amount", "30000.00", "currency", "GBP")));

        assertThat(pot.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(pot.getBody()).containsEntry("name", "House deposit");
        assertThat(pot.getBody().get("goal")).isEqualTo(Map.of("amount", "30000.00", "currency", "GBP"));

        List<?> pots = client().get().uri("/v1/accounts/{id}/pots", account.get("id")).retrieve().body(List.class);
        assertThat(pots).hasSize(1);
    }

    @Test
    void sameIdempotencyKeyReturnsTheSameAccountAndStoresOneRow() {
        UUID customerId = UUID.randomUUID();
        Map<String, Object> body = Map.of("customerId", customerId, "type", "GIA", "currency", "GBP");

        Object first = post("/v1/accounts", "retry-me", body).getBody().get("id");
        Object second = post("/v1/accounts", "retry-me", body).getBody().get("id");

        assertThat(second).isEqualTo(first);
        Integer rows = jdbc.sql("SELECT COUNT(*) FROM account WHERE customer_id = ?")
                .param(customerId.toString()).query(Integer.class).single();
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void listsTheAccountsOfACustomerOldestFirst() {
        UUID customerId = UUID.randomUUID();
        Object isa = post("/v1/accounts", "list-1",
                Map.of("customerId", customerId, "type", "ISA", "currency", "GBP")).getBody().get("id");
        Object gia = post("/v1/accounts", "list-2",
                Map.of("customerId", customerId, "type", "GIA", "currency", "GBP")).getBody().get("id");
        post("/v1/accounts", "list-3", Map.of("customerId", UUID.randomUUID(), "type", "GIA", "currency", "GBP"));

        List<Map<String, Object>> accounts = client().get().uri("/v1/accounts?customerId={id}", customerId)
                .retrieve().body(JSON_LIST);

        assertThat(accounts).extracting(account -> account.get("id")).containsExactly(isa, gia);
        assertThat(accounts.getFirst()).containsEntry("type", "ISA").containsEntry("currency", "GBP");
    }

    @Test
    void customerWithoutAccountsGetsAnEmptyList() {
        List<Map<String, Object>> accounts = client().get().uri("/v1/accounts?customerId={id}", UUID.randomUUID())
                .retrieve().body(JSON_LIST);

        assertThat(accounts).isEmpty();
    }

    @Test
    void listingAccountsWithoutACustomerIsABadRequest() {
        HttpStatusCode status = client().get().uri("/v1/accounts")
                .exchange((request, response) -> response.getStatusCode());

        assertThat(status).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownAccountIsA404Problem() {
        ResponseEntity<Map<String, Object>> response = client().get()
                .uri("/v1/accounts/{id}", UUID.randomUUID())
                .exchange((request, clientResponse) -> ResponseEntity.status(clientResponse.getStatusCode())
                        .contentType(clientResponse.getHeaders().getContentType())
                        .body(clientResponse.bodyTo(JSON_OBJECT)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getHeaders().getContentType().toString()).startsWith("application/problem+json");
        assertThat(response.getBody()).containsEntry("status", 404);
    }

    @Test
    void goalInAnotherCurrencyIsRejected() {
        Map<String, Object> account = post("/v1/accounts", "open-2",
                Map.of("customerId", UUID.randomUUID(), "type", "ISA", "currency", "GBP")).getBody();

        HttpStatusCode status = post("/v1/accounts/" + account.get("id") + "/pots", "pot-usd",
                Map.of("name", "Trip", "style", "BALANCED",
                        "goal", Map.of("amount", "100.00", "currency", "USD"))).getStatusCode();

        assertThat(status.value()).isEqualTo(422);
    }

    @Test
    void missingIdempotencyKeyIsABadRequest() {
        HttpStatusCode status = client().post().uri("/v1/accounts")
                .body(Map.of("customerId", UUID.randomUUID(), "type", "ISA", "currency", "GBP"))
                .exchange((request, response) -> response.getStatusCode());

        assertThat(status).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
