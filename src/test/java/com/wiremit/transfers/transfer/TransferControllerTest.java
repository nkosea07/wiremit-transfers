package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web slice: JSON binding, validation and error mapping. The service is mocked. */
@WebMvcTest(TransferController.class)
class TransferControllerTest {

    static final Instant CREATED_AT = Instant.parse("2026-12-08T09:15:02Z");

    @Autowired
    MockMvc mvc;

    @MockBean
    TransferService service;

    // ---------- POST /transfers ----------

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        when(service.create(any())).thenReturn(pendingTransfer(13));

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
                .andExpect(content().string(containsString("\"total\":103.00")));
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
