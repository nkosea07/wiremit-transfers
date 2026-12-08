package com.wiremit.transfers.transfer;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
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

    /** Newest first; id breaks ties between rows created in the same instant. */
    public List<Transfer> findByCustomer(long customerId, TransferStatus status) {
        String sql = "SELECT * FROM transfers WHERE customer_id = :customerId"
                + (status != null ? " AND status = :status" : "")
                + " ORDER BY created_at DESC, id DESC";
        JdbcClient.StatementSpec statement = jdbc.sql(sql).param("customerId", customerId);
        if (status != null) {
            statement = statement.param("status", status.name());
        }
        return statement.query(TRANSFER).list();
    }

    /**
     * Moves a transfer to {@code next} in one statement, only if the state machine allows it from its current
     * status. The status check and the update cannot be separated, so two concurrent cancels can never both
     * succeed. For CANCELLED this is: ... WHERE id = :id AND status IN ('PENDING').
     * Empty if the transfer is missing or its status does not allow the move.
     */
    public Optional<Transfer> transition(long id, TransferStatus next) {
        List<String> allowedFrom = TransferStatus.allowedSourcesOf(next).stream().map(Enum::name).toList();
        if (allowedFrom.isEmpty()) {
            return Optional.empty(); // nothing can move to this status (e.g. back to PENDING)
        }
        return jdbc.sql("""
                        UPDATE transfers
                        SET status = :next, updated_at = now()
                        WHERE id = :id AND status IN (:allowedFrom)
                        RETURNING *
                        """)
                .param("id", id)
                .param("next", next.name())
                .param("allowedFrom", allowedFrom)
                .query(TRANSFER)
                .optional();
    }
}
