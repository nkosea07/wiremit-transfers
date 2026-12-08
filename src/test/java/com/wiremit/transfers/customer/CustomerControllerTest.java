package com.wiremit.transfers.customer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
class CustomerControllerTest {

    @Autowired
    MockMvc mvc;

    @MockBean
    CustomerRepository customers;
    @MockBean
    RecipientRepository recipients;

    @Test
    void listsCustomers() throws Exception {
        when(customers.findAll()).thenReturn(List.of(new CustomerSummary(3, "Farai Ndlovu")));

        mvc.perform(get("/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].fullName").value("Farai Ndlovu"));
    }

    @Test
    void listsRecipientsOfACustomer() throws Exception {
        when(customers.exists(1)).thenReturn(true);
        when(recipients.findByCustomer(1)).thenReturn(List.of(new RecipientSummary(2, "Tatenda Moyo", "ZA")));

        mvc.perform(get("/customers/1/recipients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Tatenda Moyo"))
                .andExpect(jsonPath("$[0].countryCode").value("ZA"));
    }

    @Test
    void recipientsOfUnknownCustomerReturns404() throws Exception {
        when(customers.exists(99)).thenReturn(false);

        mvc.perform(get("/customers/99/recipients"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Customer 99 not found"));
        verifyNoInteractions(recipients);
    }
}
