package com.wiremit.transfers.customer;

import com.wiremit.transfers.common.NotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Read-only lookups for the web UI's pickers. Beyond the brief. */
@RestController
@Tag(name = "Customers (supporting)", description = "Supporting endpoints for the web UI (beyond the brief)")
public class CustomerController {

    private static final String SUPPORTING = "Supporting endpoint for the web UI (beyond the brief).";

    private final CustomerRepository customers;
    private final RecipientRepository recipients;

    public CustomerController(CustomerRepository customers, RecipientRepository recipients) {
        this.customers = customers;
        this.recipients = recipients;
    }

    @GetMapping("/customers")
    @Operation(summary = "List customers, ordered by name", description = SUPPORTING)
    @ApiResponse(responseCode = "200", description = "All customers")
    public List<CustomerSummary> list() {
        return customers.findAll();
    }

    @GetMapping("/customers/{customerId}/recipients")
    @Operation(summary = "List a customer's saved recipients", description = SUPPORTING)
    @ApiResponse(responseCode = "200", description = "The customer's recipients, ordered by name")
    @ApiResponse(responseCode = "404", description = "No customer with this id", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public List<RecipientSummary> recipients(@PathVariable long customerId) {
        if (!customers.exists(customerId)) {
            throw new NotFoundException("Customer " + customerId + " not found");
        }
        return recipients.findByCustomer(customerId);
    }
}
