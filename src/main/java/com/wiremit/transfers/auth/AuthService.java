package com.wiremit.transfers.auth;

import com.wiremit.transfers.common.ConflictException;
import com.wiremit.transfers.common.InvalidCredentialsException;
import com.wiremit.transfers.common.InvalidInputException;
import com.wiremit.transfers.customer.Customer;
import com.wiremit.transfers.customer.CustomerRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/** Accounts and passwords. Passwords are only ever stored as Argon2id hashes. */
@Service
public class AuthService {

    static final String EMAIL_TAKEN = "An account with this email already exists. Sign in instead.";

    private final CustomerRepository customers;
    private final PasswordEncoder passwordEncoder;

    /** A real hash of a random password, checked when the email is unknown: see authenticate. */
    private final String unknownEmailHash;

    public AuthService(CustomerRepository customers, PasswordEncoder passwordEncoder) {
        this.customers = customers;
        this.passwordEncoder = passwordEncoder;
        this.unknownEmailHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public Customer register(RegisterRequest request) {
        try {
            return customers.insert(request.fullName(), request.email(), request.phone(),
                    passwordEncoder.encode(request.password()));
        } catch (DuplicateKeyException e) {
            throw new ConflictException("email", EMAIL_TAKEN);
        }
    }

    /** Returns the customer id, or throws InvalidCredentialsException with one message for every failure. */
    public long authenticate(String email, String password) {
        Optional<CustomerRepository.Credentials> credentials = customers.findCredentialsByEmail(email);
        String hash = credentials.map(CustomerRepository.Credentials::passwordHash).orElse(null);

        // Always run one Argon2 check, so an unknown email takes as long to answer as a wrong password:
        // response times then can't be used to find out which emails have accounts.
        boolean matches = passwordEncoder.matches(password, hash != null ? hash : unknownEmailHash);
        if (hash == null || !matches) {
            throw new InvalidCredentialsException();
        }
        return credentials.get().customerId();
    }

    /** For sensitive changes (email, password): the signed-in customer must prove they know the password. */
    public void verifyCurrentPassword(long customerId, String password) {
        String hash = customers.findPasswordHash(customerId).orElse(null);
        if (hash == null || !passwordEncoder.matches(password, hash)) {
            throw new InvalidInputException("currentPassword", "Current password is incorrect");
        }
    }

    public void changePassword(long customerId, String newPassword) {
        String currentHash = customers.findPasswordHash(customerId).orElse(null);
        if (currentHash != null && passwordEncoder.matches(newPassword, currentHash)) {
            throw new InvalidInputException("newPassword", "Choose a password different from your current one");
        }
        customers.updatePasswordHash(customerId, passwordEncoder.encode(newPassword));
    }

    public Customer changeEmail(long customerId, String newEmail) {
        try {
            return customers.updateEmail(customerId, newEmail);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("email", "Another account already uses this email");
        }
    }
}
