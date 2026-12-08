package com.wiremit.transfers.transfer;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
public class TransferRepository {

    private static final RowMapper<Transfer> TRANSFER = (rs, rowNum) -> new Transfer(
            rs.getLong("id"),
            rs.getLong("customer_id"),
            rs.getLong("recipient_id"),
            rs.getBigDecimal("amount"),
            rs.getBigDecimal("fee"),
            rs.getBigDecimal("total"),
            TransferStatus.valueOf(rs.getString("status")),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    public TransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Transfer insert(long customerId, long recipientId, BigDecimal amount, BigDecimal fee, BigDecimal total) {
        return jdbc.sql("""
                        INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status)
                        VALUES (:customerId, :recipientId, :amount, :fee, :total, :status)
                        RETURNING *
                        """)
                .param("customerId", customerId)
                .param("recipientId", recipientId)
                .param("amount", amount)
                .param("fee", fee)
                .param("total", total)
                .param("status", TransferStatus.PENDING.name())
                .query(TRANSFER)
                .single();
    }

    public Optional<Transfer> findById(long id) {
        return jdbc.sql("SELECT * FROM transfers WHERE id = :id")
                .param("id", id)
                .query(TRANSFER)
                .optional();
    }
}
