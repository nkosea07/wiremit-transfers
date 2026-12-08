package com.wiremit.transfers.customer;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Every query here is scoped to one customer: "WHERE customer_id = :customerId" is how one customer can
 * never read or change another customer's recipients. Deleted recipients (deleted_at set) are invisible.
 */
@Repository
public class RecipientRepository {

    private static final String COLUMNS = "id, customer_id, full_name, country_code, phone, created_at, updated_at";

    private static final RowMapper<Recipient> RECIPIENT = (rs, rowNum) -> new Recipient(
            rs.getLong("id"),
            rs.getLong("customer_id"),
            rs.getString("full_name"),
            rs.getString("country_code"),
            rs.getString("phone"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    public RecipientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** False when the recipient does not exist, belongs to someone else, or was deleted. */
    public boolean belongsToCustomer(long recipientId, long customerId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM recipients
                            WHERE id = :recipientId AND customer_id = :customerId AND deleted_at IS NULL
                        )
                        """)
                .param("recipientId", recipientId)
                .param("customerId", customerId)
                .query(Boolean.class)
                .single();
    }

    public List<Recipient> findByCustomer(long customerId) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM recipients
                        WHERE customer_id = :customerId AND deleted_at IS NULL
                        ORDER BY full_name, id
                        """)
                .param("customerId", customerId)
                .query(RECIPIENT)
                .list();
    }

    public Optional<Recipient> find(long customerId, long recipientId) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM recipients
                        WHERE id = :id AND customer_id = :customerId AND deleted_at IS NULL
                        """)
                .param("id", recipientId)
                .param("customerId", customerId)
                .query(RECIPIENT)
                .optional();
    }

    public Recipient insert(long customerId, String fullName, String countryCode, String phone) {
        return jdbc.sql("""
                        INSERT INTO recipients (customer_id, full_name, country_code, phone)
                        VALUES (:customerId, :fullName, :countryCode, :phone)
                        RETURNING""" + " " + COLUMNS)
                .param("customerId", customerId)
                .param("fullName", fullName)
                .param("countryCode", countryCode)
                .param("phone", phone)
                .query(RECIPIENT)
                .single();
    }

    /** phone null = keep the current number. Empty if the recipient is not this customer's (or was deleted). */
    public Optional<Recipient> update(long customerId, long recipientId, String fullName, String countryCode,
                                      String phone) {
        return jdbc.sql("""
                        UPDATE recipients
                        SET full_name = :fullName, country_code = :countryCode,
                            phone = COALESCE(:phone, phone), updated_at = now()
                        WHERE id = :id AND customer_id = :customerId AND deleted_at IS NULL
                        RETURNING""" + " " + COLUMNS)
                .param("id", recipientId)
                .param("customerId", customerId)
                .param("fullName", fullName)
                .param("countryCode", countryCode)
                .param("phone", phone)
                .query(RECIPIENT)
                .optional();
    }

    /**
     * Soft delete: the row stays, because past transfers point at it (and the composite foreign key would
     * refuse a real DELETE). False if the recipient is not this customer's (or was already deleted).
     */
    public boolean delete(long customerId, long recipientId) {
        return jdbc.sql("""
                        UPDATE recipients SET deleted_at = now(), updated_at = now()
                        WHERE id = :id AND customer_id = :customerId AND deleted_at IS NULL
                        """)
                .param("id", recipientId)
                .param("customerId", customerId)
                .update() == 1;
    }
}
