package com.wiremit.transfers.customer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class CustomerRepository {

    private final JdbcClient jdbc;

    public CustomerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(long customerId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM customers WHERE id = :id)")
                .param("id", customerId)
                .query(Boolean.class)
                .single();
    }

    public List<CustomerSummary> findAll() {
        return jdbc.sql("SELECT id, full_name FROM customers ORDER BY full_name, id")
                .query((rs, rowNum) -> new CustomerSummary(rs.getLong("id"), rs.getString("full_name")))
                .list();
    }
}
