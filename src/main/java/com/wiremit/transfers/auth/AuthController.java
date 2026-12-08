package com.wiremit.transfers.auth;

import com.wiremit.transfers.account.AccountResponse;
import com.wiremit.transfers.customer.Customer;
import com.wiremit.transfers.customer.CustomerRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Register, sign in, and get a CSRF token. Signing out is POST /auth/logout, handled by Spring Security
 * (see SecurityConfig). Every POST here needs the CSRF token from GET /auth/csrf in the X-CSRF-TOKEN header.
 */
@RestController
@Tag(name = "Customer sign-in", description = "Customer accounts (beyond the brief)")
public class AuthController {

    public record CsrfTokenResponse(String headerName, String token) {
    }

    private final AuthService auth;
    private final SessionManager sessions;
    private final CustomerRepository customers;
    private final RateLimiter signInLimiter;
    private final RateLimiter registrationLimiter;

    public AuthController(AuthService auth, SessionManager sessions, CustomerRepository customers,
                          @Qualifier("signInRateLimiter") RateLimiter signInLimiter,
                          @Qualifier("registrationRateLimiter") RateLimiter registrationLimiter) {
        this.auth = auth;
        this.sessions = sessions;
        this.customers = customers;
        this.signInLimiter = signInLimiter;
        this.registrationLimiter = registrationLimiter;
    }

    @GetMapping("/auth/csrf")
    @Operation(summary = "Get the CSRF token for this session; send it back in the named header on every POST, PUT, PATCH and DELETE")
    public CsrfTokenResponse csrf(CsrfToken token) {
        return new CsrfTokenResponse(token.getHeaderName(), token.getToken());
    }

    @PostMapping("/auth/register")
    @Operation(summary = "Create an account and sign in")
    public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest body,
                                                    HttpServletRequest request, HttpServletResponse response) {
        registrationLimiter.check("register:" + request.getRemoteAddr());
        Customer customer = auth.register(body);
        sessions.signIn(customer.id(), request, response);
        return ResponseEntity.created(URI.create("/account")).body(AccountResponse.from(customer));
    }

    @PostMapping("/auth/login")
    @Operation(summary = "Sign in with email and password")
    public AccountResponse signIn(@Valid @RequestBody SignInRequest body,
                                  HttpServletRequest request, HttpServletResponse response) {
        // Per email and address: slows password guessing without letting one person lock others out.
        signInLimiter.check("sign-in:" + request.getRemoteAddr() + ":" + body.email());
        long customerId = auth.authenticate(body.email(), body.password());
        sessions.signIn(customerId, request, response);
        return AccountResponse.from(customers.findById(customerId).orElseThrow());
    }
}
