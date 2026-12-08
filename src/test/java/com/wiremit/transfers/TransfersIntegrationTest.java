package com.wiremit.transfers;

import com.wiremit.transfers.common.TransferNotCancellableException;
import com.wiremit.transfers.transfer.CreateTransferRequest;
import com.wiremit.transfers.transfer.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack against a real PostgreSQL 16, loaded with the same db/schema.sql that Compose uses.
 * test-data.sql truncates and re-seeds before every test, so tests are independent.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Sql("/test-data.sql")
class TransfersIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withCommand("postgres", "-c", "timezone=UTC")
            .withCopyFileToContainer(MountableFile.forHostPath("db/schema.sql"),
                    "/docker-entrypoint-initdb.d/01-schema.sql");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransferService transferService;

    // ---------- health ----------

    @Test
    void healthIsOkWhenDatabaseIsUp() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"ok\"}", true));
    }

    // ---------- create ----------

    @Test
    void createSavesAPendingTransferWithFeeAndTotal() throws Exception {
        postTransfer(1, 3, "100.00")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/transfers/5"))
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.createdAt", endsWith("Z")))
                .andExpect(content().string(containsString("\"amount\":100.00")))
                .andExpect(content().string(containsString("\"fee\":3.00")))
                .andExpect(content().string(containsString("\"total\":103.00")));

        // and it really is in the database
        mvc.perform(get("/transfers/5"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"total\":103.00")));
    }

    @Test
    void createAppliesTheMinimumFee() throws Exception {
        postTransfer(1, 1, "50")
                .andExpect(status().isCreated())
                .andExpect(content().string(containsString("\"amount\":50.00")))
                .andExpect(content().string(containsString("\"fee\":2.00")))
                .andExpect(content().string(containsString("\"total\":52.00")));
    }

    @Test
    void createWithUnknownCustomerReturns400() throws Exception {
        postTransfer(99, 1, "100.00")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customerId").value("customer 99 does not exist"));
    }

    @Test
    void createWithAnotherCustomersRecipientReturns400AndSavesNothing() throws Exception {
        postTransfer(1, 2, "100.00")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recipientId")
                        .value("recipient 2 is not a saved recipient of customer 1"));

        assertThat(transferCount()).isEqualTo(4);
    }

    @Test
    void createWithAmountOutOfRangeReturns400() throws Exception {
        postTransfer(1, 1, "1000.01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("amount must be between 10.00 and 1000.00 USD"));
    }

    // ---------- get ----------

    @Test
    void getReturnsTheTransfer() throws Exception {
        mvc.perform(get("/transfers/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.createdAt").value("2026-01-02T10:00:00Z"));
    }

    @Test
    void getUnknownTransferReturns404() throws Exception {
        mvc.perform(get("/transfers/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Transfer 99 not found"));
    }

    // ---------- cancel ----------

    @Test
    void cancelSucceedsOnceThenConflicts() throws Exception {
        mvc.perform(patch("/transfers/1/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(patch("/transfers/1/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Transfer 1 is CANCELLED and cannot be cancelled"));
    }

    @Test
    void cancelOfPaidTransferConflicts() throws Exception {
        mvc.perform(patch("/transfers/2/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Transfer 2 is PAID and cannot be cancelled"));
    }

    @Test
    void cancelOfUnknownTransferReturns404() throws Exception {
        mvc.perform(patch("/transfers/99/cancel")).andExpect(status().isNotFound());
    }

    @Test
    void concurrentCancelsSucceedExactlyOnce() throws Exception {
        Callable<Boolean> cancel = () -> {
            try {
                transferService.cancel(1);
                return true;
            } catch (TransferNotCancellableException e) {
                return false;
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            int successes = 0;
            for (Future<Boolean> result : pool.invokeAll(List.of(cancel, cancel))) {
                if (result.get()) {
                    successes++;
                }
            }
            assertThat(successes).isEqualTo(1);
        } finally {
            pool.shutdown();
        }
    }

    // ---------- list ----------

    @Test
    void listReturnsNewestFirst() throws Exception {
        mvc.perform(get("/customers/1/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(3, 2, 1)));
    }

    @Test
    void listFiltersByStatusCaseInsensitively() throws Exception {
        mvc.perform(get("/customers/1/transfers").param("status", "pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(3, 1)));
    }

    @Test
    void listForUnknownCustomerReturns404() throws Exception {
        mvc.perform(get("/customers/99/transfers")).andExpect(status().isNotFound());
    }

    @Test
    void listWithInvalidStatusReturns400() throws Exception {
        mvc.perform(get("/customers/1/transfers").param("status", "SENT"))
                .andExpect(status().isBadRequest());
    }

    // ---------- supporting endpoints for the web UI ----------

    @Test
    void customersAreListedByName() throws Exception {
        mvc.perform(get("/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fullName", contains("Farai Ndlovu", "Rudo Chikwanha", "Tendai Moyo")));
    }

    @Test
    void recipientsOfACustomerAreListed() throws Exception {
        mvc.perform(get("/customers/1/recipients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fullName", contains("Nyasha Moyo", "Tatenda Moyo")))
                .andExpect(jsonPath("$[1].countryCode").value("ZA"));

        mvc.perform(get("/customers/99/recipients")).andExpect(status().isNotFound());
    }

    // ---------- Idempotency-Key ----------

    @Test
    void sameKeyTwiceCreatesOneTransferAndReturnsTheSameResponse() throws Exception {
        MvcResult first = postTransfer(1, 1, "100.00", "retry-1")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andReturn();
        MvcResult second = postTransfer(1, 1, "100.00", "retry-1")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(header().string("Location", "/transfers/5"))
                .andReturn();

        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(transferCount()).isEqualTo(5); // 4 seeded + 1
    }

    @Test
    void sameKeyWithADifferentAmountReturns422AndCreatesNothing() throws Exception {
        postTransfer(1, 1, "100.00", "retry-2").andExpect(status().isCreated());

        postTransfer(1, 1, "200.00", "retry-2")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Idempotency-Key was already used with a different request"));
        assertThat(transferCount()).isEqualTo(5);
    }

    @Test
    void withoutTheHeaderEveryRequestCreatesATransferAsBefore() throws Exception {
        postTransfer(1, 1, "100.00").andExpect(status().isCreated());
        postTransfer(1, 1, "100.00").andExpect(status().isCreated());

        assertThat(transferCount()).isEqualTo(6);
    }

    @Test
    void keysAreScopedPerCustomer() throws Exception {
        postTransfer(1, 1, "100.00", "shared-key").andExpect(status().isCreated());
        postTransfer(2, 2, "100.00", "shared-key")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"));

        assertThat(transferCount()).isEqualTo(6);
    }

    @Test
    void malformedKeyReturns400() throws Exception {
        postTransfer(1, 1, "100.00", "not a valid key!")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['Idempotency-Key']")
                        .value("Idempotency-Key must be 1-64 characters: letters, digits, '-' or '_'"));
    }

    @Test
    void concurrentRequestsWithTheSameKeyCreateExactlyOneTransfer() throws Exception {
        CreateTransferRequest request = new CreateTransferRequest(1L, 1L, new BigDecimal("100.00"));
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await(); // release all threads at once
                    return transferService.create(request, "race-1").transfer().id();
                }));
            }
            start.countDown();

            Set<Long> transferIds = new HashSet<>();
            for (Future<Long> result : results) {
                transferIds.add(result.get());
            }
            assertThat(transferIds).hasSize(1);   // every caller got the same transfer
            assertThat(transferCount()).isEqualTo(5);
        } finally {
            pool.shutdown();
        }
    }

    // ---------- OpenAPI ----------

    @Test
    void openApiSpecDocumentsTheEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Wiremit Transfers API"))
                .andExpect(jsonPath("$.paths['/transfers'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/transfers/{id}/cancel'].patch.responses['409']"
                        + ".content['application/problem+json']").exists())
                .andExpect(jsonPath("$.paths['/health'].get.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/customers'].get.description")
                        .value("Supporting endpoint for the web UI (beyond the brief)."));
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("swagger-ui/index.html")));
    }

    // ---------- request id ----------

    @Test
    void everyResponseCarriesARequestId() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void anIncomingRequestIdIsEchoedBackAndIncludedInErrors() throws Exception {
        mvc.perform(get("/transfers/99").header("X-Request-Id", "demo-req-42"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Request-Id", "demo-req-42"))
                .andExpect(jsonPath("$.requestId").value("demo-req-42"));
    }

    @Test
    void validationErrorsIncludeTheGeneratedRequestId() throws Exception {
        MvcResult result = postTransfer(1, 1, "5").andExpect(status().isBadRequest()).andReturn();

        String headerId = result.getResponse().getHeader("X-Request-Id");
        assertThat(headerId).isNotBlank();
        assertThat(result.getResponse().getContentAsString()).contains("\"requestId\":\"" + headerId + "\"");
    }

    // ---------- the database's own guarantees ----------

    @Test
    void compositeForeignKeyRejectsAnotherCustomersRecipientEvenInRawSql() {
        // Bypasses the API entirely: customer 1 paying Rudo's recipient (id 2).
        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO transfers (customer_id, recipient_id, amount, fee, total)
                        VALUES (1, 2, 100.00, 3.00, 103.00)
                        """).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_recipient_belongs_to_customer");
    }

    // ---------- helpers ----------

    private ResultActions postTransfer(long customerId, long recipientId, String amount) throws Exception {
        return postTransfer(customerId, recipientId, amount, null);
    }

    private ResultActions postTransfer(long customerId, long recipientId, String amount, String idempotencyKey)
            throws Exception {
        String json = "{\"customerId\": %d, \"recipientId\": %d, \"amount\": %s}"
                .formatted(customerId, recipientId, amount);
        MockHttpServletRequestBuilder request = post("/transfers").contentType(MediaType.APPLICATION_JSON).content(json);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(request);
    }

    private int transferCount() {
        return jdbc.sql("SELECT count(*) FROM transfers").query(Integer.class).single();
    }
}
