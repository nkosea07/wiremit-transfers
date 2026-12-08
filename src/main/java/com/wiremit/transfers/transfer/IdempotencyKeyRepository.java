package com.wiremit.transfers.transfer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class IdempotencyKeyRepository {

    /** What we remember about a key: which request it was used for, and the transfer it created. */
    public record StoredKey(String requestHash, long transferId) {
    }

    private final JdbcClient jdbc;

    public IdempotencyKeyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<StoredKey> find(long customerId, String key) {
        return jdbc.sql("""
                        SELECT request_hash, transfer_id FROM idempotency_keys
                        WHERE customer_id = :customerId AND idempotency_key = :key
                        """)
                .param("customerId", customerId)
                .param("key", key)
                .query((rs, rowNum) -> new StoredKey(rs.getString("request_hash"), rs.getLong("transfer_id")))
                .optional();
    }

    /** Throws DuplicateKeyException if a concurrent request saved the same key first. */
    public void insert(long customerId, String key, String requestHash, long transferId) {
        jdbc.sql("""
                        INSERT INTO idempotency_keys (customer_id, idempotency_key, request_hash, transfer_id)
                        VALUES (:customerId, :key, :requestHash, :transferId)
                        """)
                .param("customerId", customerId)
                .param("key", key)
                .param("requestHash", requestHash)
                .param("transferId", transferId)
                .update();
    }
}
