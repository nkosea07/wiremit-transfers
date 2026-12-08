package com.wiremit.transfers.customer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class RecipientRepository {

    private final JdbcClient jdbc;

    public RecipientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** False both when the recipient does not exist and when it belongs to someone else. */
    public boolean belongsToCustomer(long recipientId, long customerId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM recipients WHERE id = :recipientId AND customer_id = :customerId
                        )
                        """)
                .param("recipientId", recipientId)
                .param("customerId", customerId)
                .query(Boolean.class)
                .single();
    }

    public List<RecipientSummary> findByCustomer(long customerId) {
        return jdbc.sql("""
                        SELECT id, full_name, country_code FROM recipients
                        WHERE customer_id = :customerId
                        ORDER BY full_name, id
                        """)
                .param("customerId", customerId)
                .query((rs, rowNum) -> new RecipientSummary(
                        rs.getLong("id"), rs.getString("full_name"), rs.getString("country_code")))
                .list();
    }
}
