package com.wiremit.transfers.customer;

import com.wiremit.transfers.common.NotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Read-only lookups for the web UI's pickers. Beyond the brief. */
@RestController
public class CustomerController {

    private final CustomerRepository customers;
    private final RecipientRepository recipients;

    public CustomerController(CustomerRepository customers, RecipientRepository recipients) {
        this.customers = customers;
        this.recipients = recipients;
    }

    @GetMapping("/customers")
    public List<CustomerSummary> list() {
        return customers.findAll();
    }

    @GetMapping("/customers/{customerId}/recipients")
    public List<RecipientSummary> recipients(@PathVariable long customerId) {
        if (!customers.exists(customerId)) {
            throw new NotFoundException("Customer " + customerId + " not found");
        }
        return recipients.findByCustomer(customerId);
    }
}
