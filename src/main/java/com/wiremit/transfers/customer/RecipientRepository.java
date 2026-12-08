package com.wiremit.transfers.customer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
}
