package com.wiremit.transfers.customer;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
public class CustomerRepository {

    /** What sign-in needs. passwordHash is null for customers who never registered (e.g. seed data). */
    public record Credentials(long customerId, String passwordHash) {
    }

    private static final String COLUMNS = "id, full_name, email, phone, created_at, updated_at";

    private static final RowMapper<Customer> CUSTOMER = (rs, rowNum) -> new Customer(
            rs.getLong("id"),
            rs.getString("full_name"),
            rs.getString("email"),
            rs.getString("phone"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant());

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

    public Optional<Customer> findById(long customerId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM customers WHERE id = :id")
                .param("id", customerId)
                .query(CUSTOMER)
                .optional();
    }

    /** email must already be lower-case (the column is stored lower-case). */
    public Optional<Credentials> findCredentialsByEmail(String email) {
        return jdbc.sql("SELECT id, password_hash FROM customers WHERE email = :email")
                .param("email", email)
                .query((rs, rowNum) -> new Credentials(rs.getLong("id"), rs.getString("password_hash")))
                .optional();
    }

    public Optional<String> findPasswordHash(long customerId) {
        return jdbc.sql("SELECT password_hash FROM customers WHERE id = :id")
                .param("id", customerId)
                .query(String.class)
                .optional();
    }

    /** Throws DuplicateKeyException if the email is already registered. */
    public Customer insert(String fullName, String email, String phone, String passwordHash) {
        return jdbc.sql("""
                        INSERT INTO customers (full_name, email, phone, password_hash)
                        VALUES (:fullName, :email, :phone, :passwordHash)
                        RETURNING""" + " " + COLUMNS)
                .param("fullName", fullName)
                .param("email", email)
                .param("phone", phone)
                .param("passwordHash", passwordHash)
                .query(CUSTOMER)
                .single();
    }

    public Customer updateDetails(long customerId, String fullName, String phone) {
        return jdbc.sql("""
                        UPDATE customers SET full_name = :fullName, phone = :phone, updated_at = now()
                        WHERE id = :id
                        RETURNING""" + " " + COLUMNS)
                .param("id", customerId)
                .param("fullName", fullName)
                .param("phone", phone)
                .query(CUSTOMER)
                .single();
    }

    /** Throws DuplicateKeyException if another customer already uses the email. */
    public Customer updateEmail(long customerId, String email) {
        return jdbc.sql("UPDATE customers SET email = :email, updated_at = now() WHERE id = :id RETURNING " + COLUMNS)
                .param("id", customerId)
                .param("email", email)
                .query(CUSTOMER)
                .single();
    }

    public void updatePasswordHash(long customerId, String passwordHash) {
        jdbc.sql("UPDATE customers SET password_hash = :passwordHash, updated_at = now() WHERE id = :id")
                .param("id", customerId)
                .param("passwordHash", passwordHash)
                .update();
    }
}
