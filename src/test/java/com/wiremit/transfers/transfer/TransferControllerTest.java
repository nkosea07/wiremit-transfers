package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.IdempotencyKeyReusedException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.common.TransferNotCancellableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web slice: JSON binding, validation and error mapping. The service is mocked. */
@WebMvcTest(TransferController.class)
@AutoConfigureMockMvc(addFilters = false) // security is covered by the integration tests
class TransferControllerTest {

    static final Instant CREATED_AT = Instant.parse("2026-12-08T09:15:02Z");

    @Autowired
    MockMvc mvc;

    @MockBean
    TransferService service;

    // ---------- POST /transfers ----------

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        when(service.create(any(), any())).thenReturn(new CreatedTransfer(pendingTransfer(13), false));

        postTransfer("""
                {"customerId": 1, "recipientId": 2, "amount": 100.00}""")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/transfers/13"))
                .andExpect(jsonPath("$.id").value(13))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-08T09:15:02Z"))
                // money keeps its two decimals on the wire
                .andExpect(content().string(containsString("\"amount\":100.00")))
                .andExpect(content().string(containsString("\"fee\":3.00")))
                .andExpect(content().string(containsString("\"total\":103.00")))
                .andExpect(header().doesNotExist("Idempotent-Replayed"));
    }

    @Test
    void idempotencyKeyHeaderIsPassedToTheService() throws Exception {
        when(service.create(any(), eq("key-1"))).thenReturn(new CreatedTransfer(pendingTransfer(13), false));

        mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-1")
                        .content(body("100.00")))
                .andExpect(status().isCreated());
    }

    @Test
    void replayedCreateReturns201WithReplayHeader() throws Exception {
        when(service.create(any(), eq("key-1"))).thenReturn(new CreatedTransfer(pendingTransfer(13), true));

        mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-1")
                        .content(body("100.00")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/transfers/13"))
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(13));
    }

    @Test
    void reusedIdempotencyKeyReturns422() throws Exception {
        when(service.create(any(), eq("key-1"))).thenThrow(new IdempotencyKeyReusedException());

        mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-1")
                        .content(body("200.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Idempotency-Key was already used with a different request"));
    }

    @Test
    void missingFieldsAreEachReported() throws Exception {
        postTransfer("{}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid request"))
                .andExpect(jsonPath("$.errors.customerId").value("customerId is required"))
                .andExpect(jsonPath("$.errors.recipientId").value("recipientId is required"))
                .andExpect(jsonPath("$.errors.amount").value("amount is required"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"9.99", "1000.01", "0", "-5.00"})
    void amountOutsideLimitsIsRejected(String amount) throws Exception {
        postTransfer(body(amount))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("amount must be between 10.00 and 1000.00 USD"));
        verifyNoInteractions(service);
    }

    @Test
    void amountWithMoreThanTwoDecimalsIsRejectedNotRounded() throws Exception {
        postTransfer(body("10.005"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("amount must have at most 2 decimal places"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"abc\"", "\"100.00\""})
    void stringAmountIsRejected(String amount) throws Exception {
        postTransfer(body(amount))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("amount must be a number"));
        verifyNoInteractions(service);
    }

    @Test
    void nonPositiveIdsAreRejected() throws Exception {
        postTransfer("""
                {"customerId": 0, "recipientId": -1, "amount": 100.00}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customerId").value("customerId must be a positive number"))
                .andExpect(jsonPath("$.errors.recipientId").value("recipientId must be a positive number"));
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        postTransfer("{\"customerId\": 1, ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"))
                .andExpect(jsonPath("$.detail").value("Request body is missing or is not valid JSON"));
        verifyNoInteractions(service);
    }

    // ---------- GET /transfers/{id} ----------

    @Test
    void getReturnsTheTransfer() throws Exception {
        when(service.get(13)).thenReturn(pendingTransfer(13));

        mvc.perform(get("/transfers/13"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(13))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void getUnknownIdReturns404() throws Exception {
        when(service.get(99)).thenThrow(new NotFoundException("Transfer 99 not found"));

        mvc.perform(get("/transfers/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Transfer 99 not found"))
                .andExpect(jsonPath("$.instance").value("/transfers/99"));
    }

    @Test
    void getNonNumericIdReturns400() throws Exception {
        mvc.perform(get("/transfers/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("id must be a number"));
        verifyNoInteractions(service);
    }

    // ---------- PATCH /transfers/{id}/cancel ----------

    @Test
    void cancelReturnsTheCancelledTransfer() throws Exception {
        Transfer pending = pendingTransfer(13);
        when(service.cancel(13)).thenReturn(new Transfer(13, 1, 2, pending.amount(), pending.fee(),
                pending.total(), TransferStatus.CANCELLED, CREATED_AT, CREATED_AT));

        mvc.perform(patch("/transfers/13/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancelNonPendingReturns409() throws Exception {
        when(service.cancel(7)).thenThrow(new TransferNotCancellableException(7, "PAID"));

        mvc.perform(patch("/transfers/7/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Transfer 7 is PAID and cannot be cancelled"));
    }

    @Test
    void cancelUnknownIdReturns404() throws Exception {
        when(service.cancel(99)).thenThrow(new NotFoundException("Transfer 99 not found"));

        mvc.perform(patch("/transfers/99/cancel"))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /customers/{id}/transfers ----------

    @Test
    void listWithoutFilterAsksForAllStatuses() throws Exception {
        when(service.listForCustomer(1, null)).thenReturn(List.of(pendingTransfer(14), pendingTransfer(13)));

        mvc.perform(get("/customers/1/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(14))
                .andExpect(jsonPath("$[1].id").value(13));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "pending", "Pending"})
    void statusFilterIsCaseInsensitive(String status) throws Exception {
        when(service.listForCustomer(1, TransferStatus.PENDING)).thenReturn(List.of(pendingTransfer(13)));

        mvc.perform(get("/customers/1/transfers").param("status", status))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void invalidStatusFilterReturns400() throws Exception {
        mvc.perform(get("/customers/1/transfers").param("status", "SENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"))
                .andExpect(jsonPath("$.errors.status").value("status must be one of PENDING, PAID, FAILED, CANCELLED"));
        verifyNoInteractions(service);
    }

    @Test
    void listForUnknownCustomerReturns404() throws Exception {
        when(service.listForCustomer(99, null)).thenThrow(new NotFoundException("Customer 99 not found"));

        mvc.perform(get("/customers/99/transfers"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Customer 99 not found"));
    }

    // ---------- helpers ----------

    static Transfer pendingTransfer(long id) {
        return new Transfer(id, 1, 2, new BigDecimal("100.00"), new BigDecimal("3.00"),
                new BigDecimal("103.00"), TransferStatus.PENDING, CREATED_AT, CREATED_AT);
    }

    private ResultActions postTransfer(String json) throws Exception {
        return mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(String amountJson) {
        return "{\"customerId\": 1, \"recipientId\": 2, \"amount\": " + amountJson + "}";
    }
}
